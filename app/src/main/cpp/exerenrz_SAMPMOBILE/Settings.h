#pragma once
/* @exrn:id-exeren-core */

#include <imgui.h>
#include <RakNet/SocketLayer.h>

class Settings {
public:
	static void initialize();

	// server
	static char* host() { return m_host; }
	static int port() { return m_port; }
	static char* pass() { return m_pass; }
	/* true hanya bila server aktif dikonfigurasi sebagai 0.3.DL. Default 0.3.7. */
	static bool protocolDl() { return m_protocolDl; }
	static bool protocolAuto() { return m_protocolAuto; }
	/* Debug-only: kirim RPC 184 sekali setelah daftar model diterima (uji M1). */
	static bool dlDebugFinish() { return m_dlDebugFinish; }

	static char* ip()
	{
		char* ip;
		if (m_host[0] < '0' || m_host[0] > '2') {
			ip = (char*) SocketLayer::Instance()->DomainNameToIP(m_host);
		}
		else {
			ip = m_host;
		}
		if (!ip) {
			return m_host;
		}
		return ip;
	}

	// settings
	static char* nick() { return m_nick; }
	static int sampversion() { return m_sampversion; }
	static bool newinterface() { return m_newinterface; }
	static bool systemkeyboard() { return m_systemkeyboard; }
	static bool timestamp() { return m_timestamp; }
	static bool fastconnect() { return m_fastconnect; }
	static bool voice() { return m_voice; }
	static bool displayfps() { return m_displayfps; }
	/* Kurangi animasi UI (aksesibilitas). */
	static bool reduceMotion() { return m_reduceMotion; }
	static bool crashReport() { return m_crashReport; }
	/* Bahasa UI native: 1 = Indonesia, 2 = English (sudah di-resolve dari "auto" oleh Java). */
	static int language() { return m_language; }
	static int fpslimit() { return m_fpslimit; }
	static int chatstrings() { return m_chatstrings; }
	static float fontsize() { return m_fontsize; }
	static ImVec2 chatpos() { return m_chatpos; }
	static ImVec2 chatsize() { return m_chatsize; }

	static bool fastjiggle() { return m_fastjiggle; }
	static void setFastJiggle(bool enable) { m_fastjiggle = enable; }
	static float cameraSensHip() { return m_cameraSensHip; }
	static float cameraSensScope() { return m_cameraSensScope; }
	static bool gyroAim() { return m_gyroAim; }

	static void setChatPos(const ImVec2& pos) { m_chatpos = pos; }
	static void setChatSize(const ImVec2& size) { m_chatsize = size; }
	static void setChatStrings(int strings) { m_chatstrings = strings; }
	static bool save();

private:
	static bool m_initialized;

	// server
	static char m_host[64];
	static int m_port;
	static char m_pass[64];
	static bool m_protocolDl;
	static bool m_protocolAuto;
	static bool m_dlDebugFinish;

	// settings
	static char m_nick[30];
	static int m_sampversion;
	static bool m_newinterface;
	static bool m_systemkeyboard;
	static bool m_timestamp;
	static bool m_fastconnect;
	static bool m_voice;
	static bool m_displayfps;
	static bool m_reduceMotion;
	static bool m_crashReport;
	static int m_language;
	static int m_fpslimit;
	static int m_chatstrings;
	static float m_fontsize;
	static ImVec2 m_chatpos;
	static ImVec2 m_chatsize;
	static bool m_fastjiggle;
	static float m_cameraSensHip;
	static float m_cameraSensScope;
	static bool m_gyroAim;
};
