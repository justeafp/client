/* @exrn:id-exeren-core */
#include "Settings.h"
#include "Client.h"

#include <cstring>

#include <rapidjson/document.h>
#include <rapidjson/filereadstream.h>
#include <rapidjson/filewritestream.h>
#include <rapidjson/prettywriter.h>

bool Settings::m_initialized = false;

// server
char Settings::m_host[64] = "127.0.0.1";
int Settings::m_port = 7777;
char Settings::m_pass[64] = "";
bool Settings::m_protocolDl = false;
bool Settings::m_protocolAuto = false;
bool Settings::m_dlDebugFinish = false;

// settings
char Settings::m_nick[30] = "samp_player";
int Settings::m_sampversion = 0;
bool Settings::m_newinterface = false;
bool Settings::m_systemkeyboard = false;
bool Settings::m_timestamp = false;
bool Settings::m_fastconnect = false;
bool Settings::m_voice = false;
bool Settings::m_displayfps = false;
bool Settings::m_reduceMotion = false;
int Settings::m_language = 1;
bool Settings::m_crashReport = false;
int Settings::m_fpslimit = 60;
int Settings::m_chatstrings = 5;
float Settings::m_fontsize = 26.0f;
ImVec2 Settings::m_chatpos = ImVec2(100.0f, 10.0f);
ImVec2 Settings::m_chatsize = ImVec2(400.0f, 150.0f);
bool Settings::m_fastjiggle = true;
float Settings::m_cameraSensHip = 1.0f;
float Settings::m_cameraSensScope = 1.0f;
bool Settings::m_gyroAim = false;

void Settings::initialize()
{
	spdlog::info("Initializing settings...");

	if (m_initialized) {
		return;
	}

	if (Client::gameDir() == nullptr) {
		spdlog::error("Failed to initialize settings. (game storage null)");
		return;
	}

	char settings_json_path[0xFF];
	sprintf(settings_json_path, "%sSAMP/settings.json", Client::gameDir());

	FILE* settings_json_file = fopen(settings_json_path, "rb");
	if (settings_json_file == nullptr) {
		spdlog::error("Failed to initialize settings. (settings file null)");
		return;
	}

	char buffer[0xFFFF];
	rapidjson::FileReadStream fileReadStream(settings_json_file, buffer, sizeof(buffer));

	rapidjson::Document settings_json;
	settings_json.ParseStream<0, rapidjson::UTF8<>, rapidjson::FileReadStream>(fileReadStream);

	// server
	strcpy(m_host, settings_json["client"]["server"]["host"].GetString());
	m_port = settings_json["client"]["server"]["port"].GetInt();
	strcpy(m_pass, settings_json["client"]["server"]["password"].GetString());
	m_protocolDl = settings_json["client"]["server"].HasMember("protocol_dl") &&
		settings_json["client"]["server"]["protocol_dl"].IsBool() &&
		settings_json["client"]["server"]["protocol_dl"].GetBool();
	m_protocolAuto = settings_json["client"]["server"].HasMember("protocol_auto") &&
		settings_json["client"]["server"]["protocol_auto"].IsBool() &&
		settings_json["client"]["server"]["protocol_auto"].GetBool();
	m_dlDebugFinish = settings_json["client"]["server"].HasMember("dl_debug_finish") &&
		settings_json["client"]["server"]["dl_debug_finish"].IsBool() &&
		settings_json["client"]["server"]["dl_debug_finish"].GetBool();

	// settings
	strcpy(m_nick, settings_json["client"]["settings"]["nick_name"].GetString());
	m_sampversion = settings_json["client"]["settings"]["samp_version"].GetInt();
	// m_newinterface = settings_json["client"]["settings"]["new_interface"].GetBool();
	m_systemkeyboard = settings_json["client"]["settings"]["system_keyboard"].GetBool();
	m_timestamp = settings_json["client"]["settings"]["timestamp"].GetBool();
	m_fastconnect = settings_json["client"]["settings"]["fast_connect"].GetBool();
	m_voice = settings_json["client"]["settings"]["voice_chat"].GetBool();
	m_displayfps = settings_json["client"]["settings"]["display_fps"].GetBool();
	m_reduceMotion = settings_json["client"]["settings"].HasMember("reduce_motion") &&
		settings_json["client"]["settings"]["reduce_motion"].IsBool() &&
		settings_json["client"]["settings"]["reduce_motion"].GetBool();
	/* A6: persetujuan kirim laporan crash, default MATI. */
	m_crashReport = settings_json["client"]["settings"].HasMember("crash_report") &&
		settings_json["client"]["settings"]["crash_report"].IsBool() &&
		settings_json["client"]["settings"]["crash_report"].GetBool();
	/* Bahasa UI native; Java menuliskan nilai yang sudah di-resolve ("id"/"en"). */
	m_language = 1;
	if (settings_json["client"]["settings"].HasMember("language") &&
		settings_json["client"]["settings"]["language"].IsString()) {
		const char* lang = settings_json["client"]["settings"]["language"].GetString();
		if (strcmp(lang, "en") == 0)
			m_language = 2;
	}
	m_fpslimit = settings_json["client"]["settings"]["fps_limit"].GetInt();
	m_chatstrings = settings_json["client"]["settings"]["chat_strings"].GetInt();
	m_fontsize = settings_json["client"]["settings"]["font_size"].GetFloat();
	m_chatpos.x = settings_json["client"]["settings"]["chat_posx"].GetInt();
	m_chatpos.y = settings_json["client"]["settings"]["chat_posy"].GetInt();
	m_chatsize.x = settings_json["client"]["settings"]["chat_sizex"].GetInt();
	m_chatsize.y = settings_json["client"]["settings"]["chat_sizey"].GetInt();
	if (settings_json["client"]["settings"].HasMember("fast_jiggle") && settings_json["client"]["settings"]["fast_jiggle"].IsBool()) {
		m_fastjiggle = settings_json["client"]["settings"]["fast_jiggle"].GetBool();
	}
	m_cameraSensHip = 1.0f;
	if (settings_json["client"]["settings"].HasMember("camera_sens_hip") &&
		settings_json["client"]["settings"]["camera_sens_hip"].IsNumber()) {
		m_cameraSensHip = settings_json["client"]["settings"]["camera_sens_hip"].GetFloat();
	}
	if (m_cameraSensHip < 0.1f) m_cameraSensHip = 0.1f;
	if (m_cameraSensHip > 3.0f) m_cameraSensHip = 3.0f;
	m_cameraSensScope = 1.0f;
	if (settings_json["client"]["settings"].HasMember("camera_sens_scope") &&
		settings_json["client"]["settings"]["camera_sens_scope"].IsNumber()) {
		m_cameraSensScope = settings_json["client"]["settings"]["camera_sens_scope"].GetFloat();
	}
	if (m_cameraSensScope < 0.1f) m_cameraSensScope = 0.1f;
	if (m_cameraSensScope > 3.0f) m_cameraSensScope = 3.0f;
	m_gyroAim = settings_json["client"]["settings"].HasMember("gyro_aim") &&
		settings_json["client"]["settings"]["gyro_aim"].IsBool() &&
		settings_json["client"]["settings"]["gyro_aim"].GetBool();

	spdlog::info("host {}", m_host);
	spdlog::info("port {}", m_port);
	spdlog::info("password {}", m_pass);
	spdlog::info("protocol_dl {}", m_protocolDl);

	spdlog::info("nick_name {}", m_nick);
	spdlog::info("samp_version {}", m_sampversion);
	spdlog::info("new_interface {}", m_newinterface);
	spdlog::info("system_keyboard {}", m_systemkeyboard);
	spdlog::info("timestamp {}", m_timestamp);
	spdlog::info("fast_connect {}", m_fastconnect);
	spdlog::info("voice_chat {}", m_voice);
	spdlog::info("display_fps {}", m_displayfps);
	spdlog::info("fps_limit {}", m_fpslimit);
	spdlog::info("chat_strings {}", m_chatstrings);
	spdlog::info("font_size {}", m_fontsize);
	spdlog::info("chat_pos {} {}", m_chatpos.x, m_chatpos.y);
	spdlog::info("chat_size {} {}", m_chatsize.x, m_chatsize.y);

	fclose(settings_json_file);

	m_initialized = true;
}

bool Settings::save()
{
	if (Client::gameDir() == nullptr) {
		spdlog::error("Failed to save settings: gameDir is null");
		return false;
	}

	char settings_json_path[0xFF];
	sprintf(settings_json_path, "%sSAMP/settings.json", Client::gameDir());

	FILE* settings_json_file = fopen(settings_json_path, "rb");
	if (settings_json_file == nullptr) {
		spdlog::error("Failed to save settings: cannot open {} for reading", settings_json_path);
		return false;
	}

	char buffer[0xFFFF];
	rapidjson::FileReadStream fileReadStream(settings_json_file, buffer, sizeof(buffer));

	rapidjson::Document doc;
	doc.ParseStream<0, rapidjson::UTF8<>, rapidjson::FileReadStream>(fileReadStream);
	fclose(settings_json_file);

	if (doc.HasParseError()) {
		spdlog::error("Failed to save settings: JSON parse error");
		return false;
	}

	if (doc.HasMember("client") && doc["client"].IsObject()) {
		auto& client = doc["client"];
		if (client.HasMember("settings") && client["settings"].IsObject()) {
			auto& s = client["settings"];
			if (s.HasMember("chat_posx")) s["chat_posx"].SetInt((int)m_chatpos.x);
			if (s.HasMember("chat_posy")) s["chat_posy"].SetInt((int)m_chatpos.y);
			if (s.HasMember("chat_sizex")) s["chat_sizex"].SetInt((int)m_chatsize.x);
			if (s.HasMember("chat_sizey")) s["chat_sizey"].SetInt((int)m_chatsize.y);
			if (s.HasMember("chat_strings")) s["chat_strings"].SetInt(m_chatstrings);
			if (s.HasMember("font_size")) s["font_size"].SetFloat(m_fontsize);
			if (s.HasMember("timestamp")) s["timestamp"].SetBool(m_timestamp);
			if (s.HasMember("fast_jiggle")) s["fast_jiggle"].SetBool(m_fastjiggle);
			else s.AddMember("fast_jiggle", m_fastjiggle, doc.GetAllocator());
			if (s.HasMember("camera_sens_hip")) s["camera_sens_hip"].SetFloat(m_cameraSensHip);
			else s.AddMember("camera_sens_hip", m_cameraSensHip, doc.GetAllocator());
			if (s.HasMember("camera_sens_scope")) s["camera_sens_scope"].SetFloat(m_cameraSensScope);
			else s.AddMember("camera_sens_scope", m_cameraSensScope, doc.GetAllocator());
			if (s.HasMember("gyro_aim")) s["gyro_aim"].SetBool(m_gyroAim);
			else s.AddMember("gyro_aim", m_gyroAim, doc.GetAllocator());
			/* Pertahankan bahasa UI agar tidak hilang saat native menyimpan. */
			rapidjson::Value langVal(rapidjson::kStringType);
			langVal.SetString(m_language == 2 ? "en" : "id", doc.GetAllocator());
			if (s.HasMember("language")) s["language"] = langVal;
			else s.AddMember("language", langVal, doc.GetAllocator());
		}
	}

	FILE* outFile = fopen(settings_json_path, "wb");
	if (!outFile) {
		spdlog::error("Failed to save settings: cannot open {} for writing", settings_json_path);
		return false;
	}

	char writeBuffer[0xFFFF];
	rapidjson::FileWriteStream os(outFile, writeBuffer, sizeof(writeBuffer));
	rapidjson::PrettyWriter<rapidjson::FileWriteStream> writer(os);
	doc.Accept(writer);
	fclose(outFile);

	spdlog::info("Settings successfully saved to {}", settings_json_path);
	return true;
}
