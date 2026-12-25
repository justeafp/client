/* @exrn:id-exeren-core */
#include "ClientCmds.h"
#include "Client.h"
#include "Settings.h"
#include "UI/UI.h"
#include "UI/UISettings.h"
#include "Java/Java.h"
#include "Game/Game.h"
#include "Net/NetGame.h"
#include "Game/AudioStream.h"
#include "Game/Screenshot.h"
#include "CEF/cef.h"

#include <thread>

extern UI* pUI;
extern NetGame* pNetGame;
extern Game* pGame;
extern AudioStream* pAudioStream;

void cmdQuit(const std::string& params)
{
	if (pUI) {
		pUI->chat()->addInfoMessage("-> Exiting game...");
	}

	if (pNetGame) {
		if (pNetGame->GetRakClient()) {
			pNetGame->GetRakClient()->Disconnect(0);
		}
	}

	if (g_java) {
		g_java->exitGame();
	}
}

void cmdRcon(const std::string& params)
{
	if (params.empty()) {
		return;
	}

	uint8_t bytePacketId = ID_RCON_COMMAND;
	RakNet::BitStream bsCommand;
	bsCommand.Write(bytePacketId);
	auto dwCmdLen = (uint32_t) strlen(params.c_str());
	bsCommand.Write(dwCmdLen);
	bsCommand.Write(params.c_str(), dwCmdLen);
	pNetGame->GetRakClient()->Send(&bsCommand, HIGH_PRIORITY, RELIABLE, 0);
}

void cmdSave(const std::string& params)
{
	CPlayerPed* pPlayer = pGame->FindPlayerPed();
	FILE* fileOut;
	uint32_t dwVehicleID;
	float fZAngle;
	char szPath[0xFF];

	sprintf(szPath, "%sSAMP/savedpositions.txt", Client::gameDir());
	fileOut = fopen(szPath, "a");

	if (!fileOut) {
		if (pUI) {
			pUI->chat()->addInfoMessage("Save failed");
		}

		return;
	}

	// incar savepos

	if (pPlayer->IsInVehicle()) {

		sa::CVehicle* pVehicle = pPlayer->GetGtaVehicle();

		dwVehicleID = GamePool_Vehicle_GetIndex(pVehicle);
		ScriptCommand(&get_car_z_angle, dwVehicleID, &fZAngle);

		fprintf(fileOut, "AddStaticVehicle(%u, %.4f, %.4f, %.4f, %.4f, %u, %u); // %s\n",
				pVehicle->m_nModelIndex,
				pVehicle->GetPosition().x,
				pVehicle->GetPosition().y,
				pVehicle->GetPosition().z,
				fZAngle, pVehicle->m_nPrimaryColor,
				pVehicle->m_nSecondaryColor,
				params.c_str());

		fclose(fileOut);

		if (pUI) {
			pUI->chat()->addInfoMessage("-> Successfully saved vehicle position");
		}

		return;
	}

	// onfoot savepos

	sa::CPed* pActor = pPlayer->m_ped;
	ScriptCommand(&get_actor_z_angle, pPlayer->m_gtaId, &fZAngle);

	fprintf(fileOut, "AddPlayerClass(%u, %.4f, %.4f, %.4f, %.4f, 0, 0, 0, 0, 0, 0); // %s\n",
			pPlayer->GetModelIndex(),
			pActor->GetPosition().x,
			pActor->GetPosition().y,
			pActor->GetPosition().z,
			fZAngle,
			params.c_str());

	if (pUI) {
		pUI->chat()->addInfoMessage("-> Successfully saved onfoot position");
	}

	fclose(fileOut);
}

void cmdDL(const std::string& params)
{
	if (pUI) {
		pUI->chat()->addInfoMessage("-> DebugLabels %s", pUI->debuglabels()->visible() ? "OFF" : "ON");
		pUI->debuglabels()->setVisible(!pUI->debuglabels()->visible());
	}
}

void cmdDW(const std::string& params)
{
	if (pUI) {
		pUI->chat()->addInfoMessage("-> DeathWindow: %s", pUI->deathwindow()->visible() ? "OFF" : "ON");
		pUI->deathwindow()->setVisible(!pUI->deathwindow()->visible());
	}
}

void cmdClearMyChat(const std::string& params)
{
	if (!pUI) {
		return;
	}

	for (int i = 0; i < 25; i++) {
		pUI->chat()->addInfoMessage(" ");
	}
}

void cmdTimestamp(const std::string& params)
{
	if (pUI) {
		pUI->chat()->addInfoMessage("-> Timestamp %s", Chat::timestamp() ? "OFF" : "ON");
		Chat::setTimestamp(!Chat::timestamp());
		pUI->chat()->performLayout();
	}
}

void cmdLauncher(const std::string& params)
{
	if (pUI) {
		pUI->chat()->addInfoMessage("-> Membuka Launcher ExSAMP...");
	}

	if (pNetGame) {
		if (pNetGame->GetRakClient()) {
			pNetGame->GetRakClient()->Disconnect(0);
		}
	}

	if (g_java) {
		g_java->openLauncher();
	}
}

void cmdCmds(const std::string& params)
{
	if (pUI) {
		pUI->chat()->addInfoMessage(" ");
 pUI->chat()->addInfoMessage("=== CLIENT COMMANDS ExSAMP ===");
		pUI->chat()->addInfoMessage("/editchat (/dragchat) -> Mode Geser & Edit Chat (Drag & Drop interaktif)");
 pUI->chat()->addInfoMessage("/launcher (/menu)     -> Buka Kembali Launcher ExSAMP");
		pUI->chat()->addInfoMessage("/quit (/q)            -> Keluar dari Game");
		pUI->chat()->addInfoMessage("/timestamp            -> On/Off Jam Timestamp Chat");
		pUI->chat()->addInfoMessage("/clearmychat          -> Bersihkan Pesan Layar Chat");
		pUI->chat()->addInfoMessage("/dl                   -> On/Off Debug Labels Kendaraan");
		pUI->chat()->addInfoMessage("/dw                   -> On/Off Death Window");
		pUI->chat()->addInfoMessage("/bbmusic (/music, /yt)-> Player Lagu In-Game (BBMusic)");
		pUI->chat()->addInfoMessage("/youtube              -> Buka YouTube Mobile In-Game");
		pUI->chat()->addInfoMessage("/cefurl <url>         -> Buka URL di CEF kustom ExSAMP (http/https)");
		pUI->chat()->addInfoMessage("/cefhide              -> Sembunyikan Semua Overlay CEF");
		pUI->chat()->addInfoMessage("/fastjiggle           -> On/Off Fast Jiggle Strafe Lincah");
		pUI->chat()->addInfoMessage("/gps (/gpsroute)      -> On/Off Garis Rute GPS Radar (Gaya GTA V)");
		pUI->chat()->addInfoMessage("/screenshot (/ss)     -> Simpan Screenshot ke SAMP/screens");
		pUI->chat()->addInfoMessage("/save                 -> Simpan Posisi Karakter");
		pUI->chat()->addInfoMessage("/rcon                 -> Login Admin RCON Console");
		pUI->chat()->addInfoMessage(" ");
	}
}

void cmdChatPos(const std::string& params)
{
	if (!pUI) return;
	int x = 0, y = 0;
	if (sscanf(params.c_str(), "%d %d", &x, &y) != 2) {
		pUI->chat()->addInfoMessage("Gunakan: /chatpos [X] [Y] atau ketik /editchat untuk menggeser langsung dengan jari!");
		pUI->chat()->addInfoMessage("Posisi saat ini: X=%d, Y=%d", (int)Settings::chatpos().x, (int)Settings::chatpos().y);
		return;
	}

	Settings::setChatPos(ImVec2((float)x, (float)y));
	UISettings::updateChatMetrics(ImGui::GetIO().DisplaySize);
	pUI->chat()->setPosition(UISettings::chatPos());
	Settings::save();
	pUI->chat()->addInfoMessage("-> Posisi chat berhasil diubah ke: X=%d, Y=%d (Tersimpan permanen!)", x, y);
}

void cmdChatSize(const std::string& params)
{
	if (!pUI) return;
	int w = 0, h = 0;
	if (sscanf(params.c_str(), "%d %d", &w, &h) != 2) {
		pUI->chat()->addInfoMessage("Gunakan: /chatsize [Lebar] [Tinggi] atau ketik /editchat");
		pUI->chat()->addInfoMessage("Ukuran saat ini: Lebar=%d, Tinggi=%d", (int)Settings::chatsize().x, (int)Settings::chatsize().y);
		return;
	}

	if (w < 150) w = 150;
	if (h < 50) h = 50;
	Settings::setChatSize(ImVec2((float)w, (float)h));
	UISettings::updateChatMetrics(ImGui::GetIO().DisplaySize);
	pUI->chat()->setFixedSize(UISettings::chatSize());
	pUI->chat()->setItemSize(UISettings::chatItemSize());
	pUI->chat()->performLayout();
	Settings::save();
	pUI->chat()->addInfoMessage("-> Ukuran chat berhasil diubah ke: Lebar=%d, Tinggi=%d (Tersimpan permanen!)", w, h);
}

void cmdChatLines(const std::string& params)
{
	if (!pUI) return;
	int lines = 0;
	if (sscanf(params.c_str(), "%d", &lines) != 1) {
		pUI->chat()->addInfoMessage("Gunakan: /chatlines [5-20] atau ketik /editchat");
		pUI->chat()->addInfoMessage("Baris saat ini: %d", Settings::chatstrings());
		return;
	}

	if (lines < 5) lines = 5;
	if (lines > 20) lines = 20;
	Settings::setChatStrings(lines);
	UISettings::updateChatMetrics(ImGui::GetIO().DisplaySize);
	pUI->chat()->setFixedSize(UISettings::chatSize());
	pUI->chat()->setItemSize(UISettings::chatItemSize());
	pUI->chat()->performLayout();
	Settings::save();
	pUI->chat()->addInfoMessage("-> Jumlah baris chat diatur ke: %d baris (Tersimpan permanen!)", lines);
}

void cmdEditChat(const std::string& params)
{
	if (!pUI || !pUI->chat()) return;
	pUI->chat()->toggleEditMode();
	if (!pUI->chat()->editMode()) {
		Settings::save();
	}
}

void cmdJetpack(const std::string& params)
{
	if (pGame->FindPlayerPed()->IsInVehicle()) {
		pUI->chat()->addInfoMessage("-> You can't use jetpack while in vehicle");
		return;
	}

	pGame->FindPlayerPed()->StartJetpack();
	pUI->chat()->addInfoMessage("-> Jetpack started");
}

void cmdFastJiggle(const std::string& params)
{
	if (!pUI) return;
	bool newState = !Settings::fastjiggle();
	Settings::setFastJiggle(newState);
	Settings::save();
	if (newState) {
		pUI->chat()->addInfoMessage("-> Fast Jiggle (Strafe Responsif Saat Nembak): [AKTIF]");
	} else {
		pUI->chat()->addInfoMessage("-> Fast Jiggle (Strafe Responsif Saat Nembak): [NONAKTIF]");
	}
}

void cmdMusic(const std::string& params)
{
	if (pUI) {
		pUI->chat()->addInfoMessage("=== [BBMusic In-Game Player] ===");
		pUI->chat()->addInfoMessage("-> Membuka Player Musik & YouTube di dalam game...");
		pUI->chat()->addInfoMessage("-> Tips: Klik tombol '-' (Minimize) untuk mendengarkan lagu sambil jalan / nembak / nyetir!");
	}
	SAMPCEF::CallJavaShowBrowser("cef/bbmusic.html", "{}");
}

void cmdYouTube(const std::string& params)
{
	if (pUI) {
		pUI->chat()->addInfoMessage("-> Membuka YouTube di dalam game...");
	}
	SAMPCEF::CallJavaShowBrowser("https://m.youtube.com",
		"{\"browser_id\":\"youtube\",\"interactive\":true,\"focused\":true}");
}

void cmdCefUrl(const std::string& params)
{
	std::string url = params;
	size_t first = url.find_first_not_of(" \t\r\n");
	size_t last = url.find_last_not_of(" \t\r\n");
	if (first == std::string::npos) {
		url.clear();
	} else {
		url = url.substr(first, last - first + 1);
	}

	bool validScheme = url.rfind("http://", 0) == 0 || url.rfind("https://", 0) == 0;
	if (!validScheme || url.size() < 10 || url.size() > 2048) {
		if (pUI) {
			pUI->chat()->addInfoMessage("Gunakan: /cefurl http://... atau https://... (maks 2048 karakter)");
		}
		return;
	}

	if (pUI) {
		pUI->chat()->addInfoMessage("-> Membuka URL di CEF kustom ExSAMP...");
	}
	SAMPCEF::CallJavaShowBrowser(url,
		"{\"browser_id\":\"live\",\"interactive\":true,\"focused\":true}");
}

void cmdCefHide(const std::string& params)
{
	SAMPCEF::CallJavaHideBrowser();
	if (pUI) {
		pUI->chat()->addInfoMessage("-> Overlay CEF disembunyikan.");
	}
}

void cmdScreenshot(const std::string& params)
{
	Screenshot::request();
}

extern void ToggleGpsRoute();
extern bool IsGpsRouteEnabled();

void cmdGps(const std::string& params)
{
	ToggleGpsRoute();
	if (pUI && pUI->chat()) {
		if (IsGpsRouteEnabled()) {
			pUI->chat()->addInfoMessage("{00E5FF}[GPS]{FFFFFF} Radar GPS Route: {00FF00}AKTIF (Gaya GTA V)");
		} else {
			pUI->chat()->addInfoMessage("{00E5FF}[GPS]{FFFFFF} Radar GPS Route: {FF0000}NONAKTIF");
		}
	}
}

void ClientCmds::initialize()
{
	spdlog::info("Initializing client commands..");

	if (Client::offlineMode()) {
		pUI->chat()->addClientCommand("j", cmdJetpack);
	}
	else {
		pUI->chat()->addClientCommand("q", cmdQuit);
		pUI->chat()->addClientCommand("quit", cmdQuit);
		pUI->chat()->addClientCommand("rcon", cmdRcon);
		pUI->chat()->addClientCommand("save", cmdSave);
		pUI->chat()->addClientCommand("dl", cmdDL);
		pUI->chat()->addClientCommand("dw", cmdDW);
		pUI->chat()->addClientCommand("clearmychat", cmdClearMyChat);
		pUI->chat()->addClientCommand("timestamp", cmdTimestamp);
		pUI->chat()->addClientCommand("clientcmds", cmdCmds);

		// Fast Jiggle toggle command
		pUI->chat()->addClientCommand("fastjiggle", cmdFastJiggle);
		pUI->chat()->addClientCommand("jiggle", cmdFastJiggle);

		// GTA V Radar GPS Line
		pUI->chat()->addClientCommand("gps", cmdGps);
		pUI->chat()->addClientCommand("gpsroute", cmdGps);

		pUI->chat()->addClientCommand("screenshot", cmdScreenshot);
		pUI->chat()->addClientCommand("ss", cmdScreenshot);

		// BBMusic & In-Game YouTube Music Player
		pUI->chat()->addClientCommand("bbmusic", cmdMusic);
		pUI->chat()->addClientCommand("music", cmdMusic);
		pUI->chat()->addClientCommand("yt", cmdMusic);
		pUI->chat()->addClientCommand("youtube", cmdYouTube);
		pUI->chat()->addClientCommand("lagu", cmdMusic);
		pUI->chat()->addClientCommand("musik", cmdMusic);

		// URL browser CEF kustom ExSAMP (0xFA over RakNet)
		pUI->chat()->addClientCommand("cefurl", cmdCefUrl);
		pUI->chat()->addClientCommand("cefhide", cmdCefHide);

		// Launcher integration command
		pUI->chat()->addClientCommand("launcher", cmdLauncher);
		pUI->chat()->addClientCommand("launch", cmdLauncher);
		pUI->chat()->addClientCommand("menu", cmdLauncher);

		// In-Game Interactive Draggable Chat commands
		pUI->chat()->addClientCommand("editchat", cmdEditChat);
		pUI->chat()->addClientCommand("dragchat", cmdEditChat);
		pUI->chat()->addClientCommand("chatdrag", cmdEditChat);
		pUI->chat()->addClientCommand("chatmove", cmdEditChat);
		pUI->chat()->addClientCommand("movechat", cmdEditChat);
		pUI->chat()->addClientCommand("chatpos", cmdChatPos);
		pUI->chat()->addClientCommand("chatsize", cmdChatSize);
		pUI->chat()->addClientCommand("chatlines", cmdChatLines);
	}
}

