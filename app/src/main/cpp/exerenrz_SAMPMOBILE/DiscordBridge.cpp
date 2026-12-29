/* @exrn:id-exeren-core */
#include <jni.h>
#include <android/log.h>

#include <cstdint>
#include <memory>
#include <mutex>
#include <string>

#include <rapidjson/document.h>

#ifdef EXSAMP_HAS_DISCORD_SDK
#include <discordpp.h>
#endif

#define DISCORD_LOG_TAG "ExSampDiscord"

namespace {

std::mutex g_discordMutex;
std::string g_discordStatus = "idle";

std::string jstringToUtf8(JNIEnv* env, jstring value)
{
	if (!env || !value) {
		return {};
	}
	const char* chars = env->GetStringUTFChars(value, nullptr);
	if (!chars) {
		return {};
	}
	std::string out(chars);
	env->ReleaseStringUTFChars(value, chars);
	return out;
}

void setStatus(const std::string& value)
{
	std::lock_guard<std::mutex> lock(g_discordMutex);
	g_discordStatus = value;
}

#ifdef EXSAMP_HAS_DISCORD_SDK

std::unique_ptr<discordpp::Client> g_client;
uint64_t g_applicationId = 0;

discordpp::Activity buildActivity(const std::string& json)
{
	discordpp::Activity activity;
	activity.SetType(discordpp::ActivityTypes::Playing);

	rapidjson::Document doc;
	doc.Parse(json.c_str());
	if (doc.HasParseError() || !doc.IsObject()) {
		return activity;
	}

	auto str = [&](const char* key) -> std::string {
		if (doc.HasMember(key) && doc[key].IsString()) {
			return doc[key].GetString();
		}
		return {};
	};
	auto num = [&](const char* key) -> int64_t {
		if (doc.HasMember(key) && doc[key].IsInt64()) {
			return doc[key].GetInt64();
		}
		return 0;
	};

	std::string details = str("details");
	if (!details.empty()) activity.SetDetails(details);
	std::string state = str("state");
	if (!state.empty()) activity.SetState(state);
	std::string detailsUrl = str("detailsUrl");
	if (!detailsUrl.empty()) activity.SetDetailsUrl(detailsUrl);
	std::string stateUrl = str("stateUrl");
	if (!stateUrl.empty()) activity.SetStateUrl(stateUrl);

	discordpp::ActivityAssets assets;
	bool hasAssets = false;
	std::string largeImage = str("largeImage");
	if (!largeImage.empty()) { assets.SetLargeImage(largeImage); hasAssets = true; }
	std::string largeText = str("largeText");
	if (!largeText.empty()) { assets.SetLargeText(largeText); hasAssets = true; }
	std::string largeUrl = str("largeUrl");
	if (!largeUrl.empty()) { assets.SetLargeUrl(largeUrl); hasAssets = true; }
	std::string smallImage = str("smallImage");
	if (!smallImage.empty()) { assets.SetSmallImage(smallImage); hasAssets = true; }
	std::string smallText = str("smallText");
	if (!smallText.empty()) { assets.SetSmallText(smallText); hasAssets = true; }
	std::string smallUrl = str("smallUrl");
	if (!smallUrl.empty()) { assets.SetSmallUrl(smallUrl); hasAssets = true; }
	if (hasAssets) activity.SetAssets(assets);

	int64_t startTimestamp = num("startTimestamp");
	if (startTimestamp > 0) {
		discordpp::ActivityTimestamps timestamps;
		timestamps.SetStart(static_cast<uint64_t>(startTimestamp) * 1000ULL);
		activity.SetTimestamps(timestamps);
	}

	std::string partyId = str("partyId");
	int64_t partyCurrent = num("partyCurrentSize");
	int64_t partyMax = num("partyMaxSize");
	std::string joinSecret = str("joinSecret");
	if (!partyId.empty() && partyCurrent > 0 && partyMax >= partyCurrent) {
		discordpp::ActivityParty party;
		party.SetId(partyId);
		party.SetCurrentSize(static_cast<int32_t>(partyCurrent));
		party.SetMaxSize(static_cast<int32_t>(partyMax));
		activity.SetParty(party);
		activity.SetSupportedPlatforms(discordpp::ActivityGamePlatforms::Android);
	}
	if (!joinSecret.empty()) {
		discordpp::ActivitySecrets secrets;
		secrets.SetJoin(joinSecret);
		activity.SetSecrets(secrets);
	}

	std::string label1 = str("button1Label");
	std::string url1 = str("button1Url");
	if (!label1.empty() && !url1.empty()) {
		discordpp::ActivityButton button;
		button.SetLabel(label1);
		button.SetUrl(url1);
		activity.AddButton(button);
	}
	std::string label2 = str("button2Label");
	std::string url2 = str("button2Url");
	if (!label2.empty() && !url2.empty()) {
		discordpp::ActivityButton button;
		button.SetLabel(label2);
		button.SetUrl(url2);
		activity.AddButton(button);
	}

	int64_t statusDisplay = num("statusDisplayType");
	if (statusDisplay == 1) {
		activity.SetStatusDisplayType(discordpp::StatusDisplayTypes::State);
	} else if (statusDisplay == 2) {
		activity.SetStatusDisplayType(discordpp::StatusDisplayTypes::Details);
	} else {
		activity.SetStatusDisplayType(discordpp::StatusDisplayTypes::Name);
	}

	return activity;
}

#endif

} // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_ro_exerenrzsampmobile_launcher_discord_DiscordSdkBridge_nativeAvailable(JNIEnv*, jclass)
{
#ifdef EXSAMP_HAS_DISCORD_SDK
	return JNI_TRUE;
#else
	return JNI_FALSE;
#endif
}

extern "C" JNIEXPORT void JNICALL
Java_ro_exerenrzsampmobile_launcher_discord_DiscordSdkBridge_nativeSetApplicationId(
	JNIEnv*, jclass, jlong applicationId)
{
#ifdef EXSAMP_HAS_DISCORD_SDK
	if (applicationId <= 0) {
		return;
	}
	std::lock_guard<std::mutex> lock(g_discordMutex);
	uint64_t appId = static_cast<uint64_t>(applicationId);
	if (!g_client) {
		g_client = std::make_unique<discordpp::Client>();
	}
	if (g_applicationId != appId) {
		g_client->SetApplicationId(appId);
		g_applicationId = appId;
	}
	g_discordStatus = "connected";
#else
	(void) applicationId;
#endif
}

extern "C" JNIEXPORT jboolean JNICALL
Java_ro_exerenrzsampmobile_launcher_discord_DiscordSdkBridge_nativeUpdate(
	JNIEnv* env, jclass, jstring activityJson, jlong applicationId)
{
#ifdef EXSAMP_HAS_DISCORD_SDK
	std::string json = jstringToUtf8(env, activityJson);
	if (json.empty()) {
		return JNI_FALSE;
	}
	discordpp::Activity activity = buildActivity(json);

	discordpp::Client* client = nullptr;
	{
		std::lock_guard<std::mutex> lock(g_discordMutex);
		uint64_t appId = static_cast<uint64_t>(applicationId);
		if (!g_client) {
			g_client = std::make_unique<discordpp::Client>();
		}
		if (g_applicationId != appId) {
			g_client->SetApplicationId(appId);
			g_applicationId = appId;
		}
		g_discordStatus = "updating";
		client = g_client.get();
	}
	if (client) {
		client->UpdateRichPresence(std::move(activity), [](const discordpp::ClientResult& result) {
			setStatus(result.Successful() ? "updated" : "update-failed");
		});
	}
	return JNI_TRUE;
#else
	(void) env;
	(void) activityJson;
	(void) applicationId;
	return JNI_FALSE;
#endif
}

extern "C" JNIEXPORT void JNICALL
Java_ro_exerenrzsampmobile_launcher_discord_DiscordSdkBridge_nativeClear(JNIEnv*, jclass)
{
#ifdef EXSAMP_HAS_DISCORD_SDK
	std::lock_guard<std::mutex> lock(g_discordMutex);
	if (g_client) {
		g_client->ClearRichPresence();
	}
	g_discordStatus = "cleared";
#endif
}

extern "C" JNIEXPORT void JNICALL
Java_ro_exerenrzsampmobile_launcher_discord_DiscordSdkBridge_nativeTick(JNIEnv*, jclass)
{
	// Callback SDK diproses oleh runtime native Discord; tidak ada polling manual.
}

extern "C" JNIEXPORT jstring JNICALL
Java_ro_exerenrzsampmobile_launcher_discord_DiscordSdkBridge_nativeStatus(JNIEnv* env, jclass)
{
	std::lock_guard<std::mutex> lock(g_discordMutex);
	return env->NewStringUTF(g_discordStatus.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_ro_exerenrzsampmobile_launcher_discord_DiscordSdkBridge_nativeVersion(JNIEnv* env, jclass)
{
#ifdef EXSAMP_HAS_DISCORD_SDK
	return env->NewStringUTF("discord_social_sdk");
#else
	return env->NewStringUTF("stub");
#endif
}
