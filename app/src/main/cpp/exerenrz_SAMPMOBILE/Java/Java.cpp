/* @exrn:id-exeren-core */
//
// Created by EXERENRZ on 2026/8/25.
//
#include "Java.h"
#include <cstdarg>
#include "../../Client.h"
#include "../../UI/UI.h"
#include "../../Game/Game.h"
#include "../../Net/NetGame.h"
#include "../../Net/CustomModelDownloader.h"
#include "../../CEF/cef.h"
#include "../../CEF/OmpCefManager.h"
#include "../../Deps/Encoding/include/encoding.h"

extern UI* pUI;
extern NetGame* pNetGame;

/* Pembungkus lookup JNI: exception yang menggantung dibersihkan dan dicatat,
 * sehingga tidak bocor ke panggilan JNI berikutnya (penyebab abort "pending exception"). */
static jmethodID safeGetMethodID(JNIEnv* env, jclass cls, const char* name, const char* sig)
{
	if (!env || !cls) return nullptr;
	jmethodID id = env->GetMethodID(cls, name, sig);
	if (env->ExceptionCheck()) {
		env->ExceptionClear();
		spdlog::error("JNI: method {}{} tidak ditemukan", name, sig);
		return nullptr;
	}
	if (!id) {
		spdlog::error("JNI: method {}{} null", name, sig);
	}
	return id;
}

static jfieldID safeGetFieldID(JNIEnv* env, jclass cls, const char* name, const char* sig)
{
	if (!env || !cls) return nullptr;
	jfieldID id = env->GetFieldID(cls, name, sig);
	if (env->ExceptionCheck()) {
		env->ExceptionClear();
		spdlog::error("JNI: field {}:{} tidak ditemukan", name, sig);
		return nullptr;
	}
	if (!id) {
		spdlog::error("JNI: field {}:{} null", name, sig);
	}
	return id;
}

static jclass safeFindClass(JNIEnv* env, const char* name)
{
	if (!env) return nullptr;
	jclass cls = env->FindClass(name);
	if (env->ExceptionCheck()) {
		env->ExceptionClear();
		spdlog::error("JNI: class {} tidak ditemukan", name);
		return nullptr;
	}
	return cls;
}

/* Panggil method void hanya bila jmethodID valid, lalu bersihkan exception
 * yang mungkin timbul di Java agar tidak menggantung ke panggilan berikutnya. */
static void callVoid(JNIEnv* env, jobject obj, jmethodID id, const char* name, ...)
{
	if (!env || !obj) return;
	if (!id) {
		spdlog::error("JNI: {} tidak tersedia; panggilan dilewati", name);
		return;
	}
	va_list args;
	va_start(args, name);
	env->CallVoidMethodV(obj, id, args);
	va_end(args);
	if (env->ExceptionCheck()) {
		env->ExceptionDescribe();
		env->ExceptionClear();
		spdlog::error("JNI: exception di Java saat {}", name);
	}
}

Java::Java(JNIEnv* env, jobject sampObj, jobject uiObj)
{
	spdlog::info("Initializing java..");

	m_dlStartDownload = nullptr;
	m_dlCancelDownloads = nullptr;
	m_onServerConnected = nullptr;
	m_onPlayersUpdated = nullptr;
	m_onServerDisconnected = nullptr;

	if (!sampObj || !uiObj) {
		spdlog::error("Invalid java objects");
		return;
	}

	m_sampActivity = env->NewGlobalRef(sampObj);
	m_uiActivity = env->NewGlobalRef(uiObj);

	jclass sampClass = env->GetObjectClass(sampObj);
	if (!sampClass) {
		spdlog::error("SAMP class not found");
		return;
	}

	jclass uiClass = env->GetObjectClass(uiObj);
	if (!uiClass) {
		spdlog::error("UI class not found");
		return;
	}

	m_setPauseState = safeGetMethodID(env, uiClass, "setPauseState", "(Z)V");

	m_showLoadingScreen = safeGetMethodID(env, uiClass, "showLoadingScreen", "(Z)V");
	m_showKeyboard = safeGetMethodID(env, uiClass, "showKeyboard", "(Z)V");
	m_showDialog = safeGetMethodID(env, uiClass, "showDialog", "(IILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V");
	m_showEditObject = safeGetMethodID(env, uiClass, "showEditObject", "(Z)V");

	m_showWantedLevel = safeGetMethodID(env, uiClass, "showWantedLevel", "(Z)V");
	m_setWantedLevel = safeGetMethodID(env, uiClass, "setWantedLevel", "(I)V");

	m_exitGame = safeGetMethodID(env, uiClass, "exitGame", "()V");
	m_openLauncher = safeGetMethodID(env, uiClass, "openLauncher", "()V");
	m_setTextDrawSelectState = safeGetMethodID(env, uiClass, "setTextDrawSelectState", "(Z)V");

	m_dlStartDownload = safeGetMethodID(env, sampClass, "dlStartDownload", "(JLjava/lang/String;IJLjava/lang/String;Ljava/lang/String;)V");
	m_dlCancelDownloads = safeGetMethodID(env, sampClass, "dlCancelDownloads", "()V");
	m_onServerConnected = safeGetMethodID(env, sampClass, "onNativeServerConnected", "(Ljava/lang/String;II)V");
	m_onPlayersUpdated = safeGetMethodID(env, sampClass, "onNativePlayersUpdated", "(II)V");
	m_onServerDisconnected = safeGetMethodID(env, sampClass, "onNativeServerDisconnected", "()V");

	env->DeleteLocalRef(sampClass);
	env->DeleteLocalRef(uiClass);
}

JNIEnv* Java::getEnv()
{
	if (!Client::javaVM()) {
		spdlog::error("No java vm");
		return nullptr;
	}

	JNIEnv* env;
	if (Client::javaVM()->GetEnv((void**) &env, JNI_VERSION_1_6) != JNI_OK) {
		spdlog::error("Failed to get env");
		return nullptr;
	}

	return env;
}

jstring createJString(JNIEnv* env, const char* text)
{
	if (!env) return nullptr;
	if (text == nullptr) text = "";
	jclass strClass = safeFindClass(env, "java/lang/String");
	if (!strClass) return nullptr;
	jmethodID ctorID = safeGetMethodID(env, strClass, "<init>", "([BLjava/lang/String;)V");
	if (!ctorID) return nullptr;
	jstring encoding = env->NewStringUTF("UTF-8");

	jbyteArray bytes = env->NewByteArray(strlen(text));
	env->SetByteArrayRegion(bytes, 0, strlen(text), (jbyte*) text);
	return (jstring) env->NewObject(strClass, ctorID, bytes, encoding);
}

void Java::setPauseState(bool pause)
{
	JNIEnv* env = getEnv();
	if (!env) {
		spdlog::error("No env");
		return;
	}
	callVoid(env, m_uiActivity, m_setPauseState, "setPauseState", pause);
}

void Java::showLoadingScreen(bool show)
{
	JNIEnv* env = getEnv();
	if (!env) {
		spdlog::error("No env");
		return;
	}
	callVoid(env, m_uiActivity, m_showLoadingScreen, "showLoadingScreen", show);
}

void Java::showKeyboard(bool show)
{
	JNIEnv* env = getEnv();
	if (!env) {
		spdlog::error("No env");
		return;
	}
	callVoid(env, m_uiActivity, m_showKeyboard, "showKeyboard", show);
}

void Java::showDialog(int dialog_id, int dialog_style, char* title, char* message, char* button1, char* button2)
{
	JNIEnv* env = getEnv();

	if (!env) {
		spdlog::error("No env");
		return;
	}

	jstring jtitle = createJString(env, title);
	jstring jmessage = createJString(env, message);
	jstring jbutton1 = createJString(env, button1);
	jstring jbutton2 = createJString(env, button2);

	env->CallVoidMethod(m_uiActivity, m_showDialog, dialog_id, dialog_style, jtitle, jmessage, jbutton1, jbutton2);
}

void Java::showEditObject(bool show)
{
	JNIEnv* env = getEnv();
	if (!env) {
		spdlog::error("No env");
		return;
	}

	callVoid(env, m_uiActivity, m_showEditObject, "showEditObject", show);
}

void Java::showWantedLevel(bool show)
{
	JNIEnv* env = getEnv();
	if (!env) {
		spdlog::error("No env");
		return;
	}

	callVoid(env, m_uiActivity, m_showWantedLevel, "showWantedLevel", show);
}

void Java::setWantedLevel(int level)
{
	JNIEnv* env = getEnv();
	if (!env) {
		spdlog::error("No env");
		return;
	}

	callVoid(env, m_uiActivity, m_setWantedLevel, "setWantedLevel", level);
}

void Java::exitGame()
{
	JNIEnv* env = getEnv();
	if (!env) {
		spdlog::error("No env");
		return;
	}

	callVoid(env, m_uiActivity, m_exitGame, "exitGame");
}

void Java::openLauncher()
{
	JNIEnv* env = getEnv();
	if (!env) {
		spdlog::error("No env");
		return;
	}
	/* Jangan panggil method null: itu memicu abort JNI (crash native). */
	if (!m_openLauncher) {
		spdlog::warn("openLauncher: method tidak tersedia di UI.java");
		return;
	}

	callVoid(env, m_uiActivity, m_openLauncher, "openLauncher");
}

void Java::setTextDrawSelectState(bool state)
{
	JNIEnv* env = getEnv();
	if (!env) {
		return;
	}

	callVoid(env, m_uiActivity, m_setTextDrawSelectState, "setTextDrawSelectState", (jboolean) state);
}

void Java::dlStartDownload(long long jobId, const char* host, int port, unsigned int crc, const char* ext, const char* url)
{
	JNIEnv* env = getEnv();
	if (!env) {
		spdlog::error("No env");
		return;
	}
	jstring jhost = createJString(env, host ? host : "");
	jstring jext = createJString(env, ext ? ext : "");
	jstring jurl = createJString(env, url ? url : "");
	callVoid(env, m_sampActivity, m_dlStartDownload, "dlStartDownload",
		(jlong) jobId, jhost, (jint) port, (jlong) (crc & 0xFFFFFFFFu), jext, jurl);
	if (jhost) env->DeleteLocalRef(jhost);
	if (jext) env->DeleteLocalRef(jext);
	if (jurl) env->DeleteLocalRef(jurl);
}

void Java::dlCancelDownloads()
{
	JNIEnv* env = getEnv();
	if (!env) {
		spdlog::error("No env");
		return;
	}
	callVoid(env, m_sampActivity, m_dlCancelDownloads, "dlCancelDownloads");
}

void Java::onServerConnected(const char* hostName, int players, int maxPlayers)
{
	JNIEnv* env = getEnv();
	if (!env) {
		return;
	}
	std::string utf8 = Encoding::cp2utf(hostName ? hostName : "");
	jstring jName = createJString(env, utf8.c_str());
	callVoid(env, m_sampActivity, m_onServerConnected, "onNativeServerConnected",
		jName, (jint) players, (jint) maxPlayers);
	if (jName) env->DeleteLocalRef(jName);
}

void Java::onPlayersUpdated(int players, int maxPlayers)
{
	JNIEnv* env = getEnv();
	if (!env) {
		return;
	}
	callVoid(env, m_sampActivity, m_onPlayersUpdated, "onNativePlayersUpdated",
		(jint) players, (jint) maxPlayers);
}

void Java::onServerDisconnected()
{
	JNIEnv* env = getEnv();
	if (!env) {
		return;
	}
	callVoid(env, m_sampActivity, m_onServerDisconnected, "onNativeServerDisconnected");
}


const std::string EXPECTED_SIGNATURE(OBFUSCATE("89cb277c5cd1a90145acb3c2a89cea995bfbd3b3e5ebe2b180d2248efc4aa041"));

extern "C" JNIEXPORT jboolean JNICALL Java_ro_exerenrzsampmobile_launcher_utils_SignatureChecker_nativeCheckSignature(JNIEnv* env, jclass clazz, jstring computedSignature)
{
	const char* computedSignatureCStr = env->GetStringUTFChars(computedSignature, nullptr);
	std::string computedSignatureStr(computedSignatureCStr);
	env->ReleaseStringUTFChars(computedSignature, computedSignatureCStr);


	return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL Java_ro_exerenrzsampmobile_game_SAMP_initializeSAMP(JNIEnv* env, jobject sampObj, jobject uiObj, jstring gameDir, jboolean isOffline)
{
	const char* gameDirCStr = env->GetStringUTFChars(gameDir, nullptr);
	std::string gameDirStr(gameDirCStr);
	env->ReleaseStringUTFChars(gameDir, gameDirCStr);



	Client::initialize(gameDirStr, isOffline);
	g_java = new Java(env, sampObj, uiObj);

	// Inisialisasi sistem CEF – teruskan referensi JVM + objek UI Java
	SAMPCEF::Initialize(env, uiObj);
	OmpCef::Manager::Initialize(env, uiObj);
	spdlog::info("SAMPCEF system initialized.");
}

static std::string jstringToStd(JNIEnv* env, jstring value)
{
	if (!env || !value) return std::string();
	const char* chars = env->GetStringUTFChars(value, nullptr);
	if (!chars) return std::string();
	std::string result(chars);
	env->ReleaseStringUTFChars(value, chars);
	return result;
}

extern "C" JNIEXPORT void JNICALL Java_ro_exerenrzsampmobile_game_SAMP_nativeOnDlProgress(
	JNIEnv* env, jclass clazz, jlong jobId, jstring crcHex, jstring ext, jlong done, jlong total)
{
	(void) clazz;
	std::string crc = jstringToStd(env, crcHex);
	std::string extension = jstringToStd(env, ext);
	dl::onDownloadProgress((uint64_t) jobId, crc.c_str(), extension.c_str(), (uint64_t) done, (uint64_t) total);
}

extern "C" JNIEXPORT void JNICALL Java_ro_exerenrzsampmobile_game_SAMP_nativeOnDlComplete(
	JNIEnv* env, jclass clazz, jlong jobId, jstring crcHex, jstring ext, jstring path)
{
	(void) clazz;
	std::string crc = jstringToStd(env, crcHex);
	std::string extension = jstringToStd(env, ext);
	std::string filePath = jstringToStd(env, path);
	dl::onDownloadComplete((uint64_t) jobId, crc.c_str(), extension.c_str(), filePath.c_str());
}

extern "C" JNIEXPORT void JNICALL Java_ro_exerenrzsampmobile_game_SAMP_nativeOnDlFailed(
	JNIEnv* env, jclass clazz, jlong jobId, jstring crcHex, jstring ext, jstring reason)
{
	(void) clazz;
	std::string crc = jstringToStd(env, crcHex);
	std::string extension = jstringToStd(env, ext);
	std::string failure = jstringToStd(env, reason);
	dl::onDownloadFailed((uint64_t) jobId, crc.c_str(), extension.c_str(), failure.c_str());
}

extern "C" JNIEXPORT void JNICALL Java_ro_exerenrzsampmobile_game_ui_UI_keyboardSend(JNIEnv* env, jobject obj, jbyteArray str)
{
	jboolean isCopy = true;
	jbyte* msg = env->GetByteArrayElements(str, &isCopy);
	jsize length = env->GetArrayLength(str);

	std::string str_string((char*) msg, length);

	if (pUI) {
		pUI->chat()->keyboardEvent(str_string);
	}

	env->ReleaseByteArrayElements(str, msg, JNI_ABORT);
}

extern "C" JNIEXPORT void JNICALL Java_ro_exerenrzsampmobile_game_ui_UI_sendDialogResponse(JNIEnv* env, jobject obj, jint dialog_id, jint button_id, jint list_item, jbyteArray str)
{
	spdlog::info("Java_com_samp_game_ui_UI_sendDialogResponse");

	jboolean isCopy = true;

	jbyte* msg = env->GetByteArrayElements(str, &isCopy);
	jsize length = env->GetArrayLength(str);

	std::string szStr((char*) msg, length);

	if (pNetGame) {
		pNetGame->SendDialogResponse(dialog_id, button_id, list_item, (char*) szStr.c_str());
	}

	env->ReleaseByteArrayElements(str, msg, JNI_ABORT);
}

/**
 * JNI Handler: dipanggil dari UI.java ketika JS browser memanggil
 * window.SampCEF.triggerEvent(eventName, eventData)
 * Method signature: native void cefSendEvent(String eventName, String eventData)
 */
extern "C" JNIEXPORT void JNICALL Java_ro_exerenrzsampmobile_game_ui_UI_cefSendEvent(
        JNIEnv* env, jobject obj, jstring jeventName, jstring jeventData)
{
    SAMPCEF::OnJSEvent(env, jeventName, jeventData);
}

