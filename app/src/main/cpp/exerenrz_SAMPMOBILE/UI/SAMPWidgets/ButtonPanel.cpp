/* @exrn:id-exeren-core */
#include "../UI.h"
#include "../../Game/Game.h"
#include "../../Game/Scripting.h"
#include "../../Game/BlockPunchController.h"
#include "../../Net/NetGame.h"
#include "../../Client.h"

/* ButtonPanel */

extern UI* pUI;
extern Game* pGame;
extern NetGame* pNetGame;

ButtonPanel::ButtonPanel()
		: Layout(Orientation::HORIZONTAL)
{
	m_extended = false;

	m_extend = new Button(">>", UISettings::fontSize() / 2);
	m_esc = new Button("ESC", UISettings::fontSize() / 2);
	m_tab = new Button("TAB", UISettings::fontSize() / 2);
	m_alt = new Button("ALT", UISettings::fontSize() / 2);
	m_spc = new Button("SPC", UISettings::fontSize() / 2);
	m_f = new Button("F", UISettings::fontSize() / 2);
	m_h = new Button("H", UISettings::fontSize() / 2);
	m_2 = new Button("2", UISettings::fontSize() / 2);
	m_y = new Button("Y", UISettings::fontSize() / 2);
	m_n = new Button("N", UISettings::fontSize() / 2);
	m_c = new Button("C", UISettings::fontSize() / 2);
	//m_g = new Button("G", UISettings::fontSize() / 2);

	m_extend->setCallback([&]() {
		if (extended()) {
			minimize();
		}
		else {
			maximize();
		}
	});

	m_esc->setCallback([]() {
		if (pUI->scoreboard()->visible()) {
			pUI->scoreboard()->setVisible(false);
		}

		if (pNetGame) {
			if (pNetGame->GetTextDrawPool()) {
				pNetGame->GetTextDrawPool()->SetSelectState(false);
			}
		}
	});

	m_tab->setCallback([]() {
		if (!pUI->dialog()->visible() && !pUI->keyboard()->visible()) {
			/* Pakai isOpen supaya tap saat animasi tutup tetap membuka panel. */
			pUI->scoreboard()->setVisible(!pUI->scoreboard()->isOpen());
		}

		if (!pGame->FindPlayerPed()->IsInVehicle()) {
			LocalPlayerKeys.bKeys[ePadKeys::KEY_ACTION] = true;
		}
	});

	m_alt->setCallback([]() {
		if (pGame->FindPlayerPed()->IsInVehicle()) {
			LocalPlayerKeys.bKeys[ePadKeys::KEY_FIRE] = true;
		}
		else {
			LocalPlayerKeys.bKeys[ePadKeys::KEY_WALK] = true;
		}
	});

	m_spc->setCallback([]() {
		if (pGame->FindPlayerPed()->IsInVehicle()) {
			LocalPlayerKeys.bKeys[ePadKeys::KEY_HANDBRAKE] = true;
		}
		else {
			LocalPlayerKeys.bKeys[ePadKeys::KEY_SPRINT] = true;
		}
	});

	m_f->setCallback([]() {
		LocalPlayerKeys.bKeys[ePadKeys::KEY_SECONDARY_ATTACK] = true;
	});

	m_h->setCallback([]() {
		if (pGame->FindPlayerPed()->IsInVehicle() && !pGame->FindPlayerPed()->IsAPassenger()) {
			LocalPlayerKeys.bKeys[ePadKeys::KEY_CROUCH] = true;
		}
		else {
			LocalPlayerKeys.bKeys[ePadKeys::KEY_CTRL_BACK] = true;
		}
	});

	m_2->setCallback([]() {
		LocalPlayerKeys.bKeys[ePadKeys::KEY_SUBMISSION] = true;
	});

	m_y->setCallback([]() {
		LocalPlayerKeys.bKeys[ePadKeys::KEY_YES] = true;
	});

	m_n->setCallback([]() {
		LocalPlayerKeys.bKeys[ePadKeys::KEY_NO] = true;
	});

	m_c->setCallback([]() {
		LocalPlayerKeys.bKeys[ePadKeys::KEY_CROUCH] = true;
	});

	/*m_g->setCallback([]() {
		if (pNetGame && pNetGame->GetPlayerPool() && pNetGame->GetPlayerPool()->GetLocalPlayer()) {
			pNetGame->GetPlayerPool()->GetLocalPlayer()->EnterVehicleAsPassenger();
		}
	});*/

	addChild(m_extend);
	addChild(m_esc);
	addChild(m_tab);
	addChild(m_alt);
	addChild(m_spc);
	addChild(m_f);
	addChild(m_h);
	addChild(m_2);
	addChild(m_y);
	addChild(m_n);
	addChild(m_c);
	//addChild(m_g);

	minimize();
}

void ButtonPanel::minimize()
{
	m_extended = false;

	m_extend->setVisible(true);
	m_extend->setCaption(">>");

	m_esc->setVisible(false);
	m_tab->setVisible(false);
	m_alt->setVisible(false);
	m_spc->setVisible(false);
	m_f->setVisible(false);
	m_h->setVisible(false);
	m_2->setVisible(false);
	m_y->setVisible(false);
	m_n->setVisible(false);
	m_c->setVisible(false);
	//m_g->setVisible(false);
}

void ButtonPanel::maximize()
{
	m_extended = true;

	m_extend->setVisible(true);
	m_extend->setCaption("<<");

	m_esc->setVisible(true);
	m_tab->setVisible(true);
	m_alt->setVisible(true);
	m_spc->setVisible(true);
	m_f->setVisible(true);
	m_h->setVisible(true);
	m_2->setVisible(true);
	m_y->setVisible(true);
	m_n->setVisible(true);
	m_c->setVisible(true);
	//m_g->setVisible(true);
}

/* PassengerButton */

ButtonPanel::PassengerButton::PassengerButton()
		: Image("samp", "gtexture")
{

}

bool ButtonPanel::PassengerButton::visible()
{
	if (!pNetGame || !pGame) return false;
	if (pNetGame->GetTextDrawPool() && pNetGame->GetTextDrawPool()->GetState()) return false;
	if (pUI && (pUI->dialog()->visible() || pUI->keyboard()->visible() || pUI->scoreboard()->visible())) return false;
	if (!pGame->IsGameInputEnabled()) return false;

	CVehiclePool* pVehiclePool = pNetGame->GetVehiclePool();
	CPlayerPed* pPlayerPed = pGame->FindPlayerPed();

	if (pVehiclePool && pPlayerPed && !pPlayerPed->IsInVehicle() && !pPlayerPed->IsAPassenger() && !pPlayerPed->IsDead()) {
		VEHICLEID ClosetVehicleID = pVehiclePool->FindNearestToLocalPlayerPed();
		if (ClosetVehicleID < MAX_VEHICLES && pVehiclePool->GetSlotState(ClosetVehicleID)) {
			CVehicle* pVehicle = pVehiclePool->GetAt(ClosetVehicleID);
			if (pVehicle && pVehicle->GetDistanceFromLocalPlayerPed() < 4.0f) {
				return true;
			}
		}
	}
	return false;
}

void ButtonPanel::PassengerButton::draw(ImGuiRenderer* renderer)
{
	if (visible()) {
		Image::draw(renderer);
	}
}

void ButtonPanel::PassengerButton::touchPopEvent()
{
	if (visible()) {
		if (pNetGame && pNetGame->GetPlayerPool() && pNetGame->GetPlayerPool()->GetLocalPlayer()) {
			pNetGame->GetPlayerPool()->GetLocalPlayer()->EnterVehicleAsPassenger();
		}
	}
}

#include "BlockPunchTextures.inl"

#define STBI_ONLY_PNG
#define STB_IMAGE_STATIC
#define STB_IMAGE_IMPLEMENTATION
#include <stb_image.h>

static RwTexture* CreateRwTextureFromRGBA(const unsigned char* pixels, int width, int height)
{
	if (!pixels || width <= 0 || height <= 0) return nullptr;

	RwImage* img = RwImageCreate(width, height, 32);
	if (!img) return nullptr;

	RwImageAllocatePixels(img);
	if (!img->cpPixels) {
		RwImageDestroy(img);
		return nullptr;
	}

	RwUInt8* dest = img->cpPixels;
	for (int y = 0; y < img->height; y++) {
		memcpy(dest, pixels + (img->stride * y), img->stride);
		dest += img->stride;
	}

	RwInt32 w, h, d, flags;
	RwImageFindRasterFormat(img, rwRASTERTYPETEXTURE, &w, &h, &d, &flags);
	RwRaster* raster = RwRasterCreate(w, h, d, flags);
	if (!raster) {
		RwImageDestroy(img);
		return nullptr;
	}

	raster = RwRasterSetFromImage(raster, img);
	RwImageDestroy(img);

	RwTexture* texture = RwTextureCreate(raster);
	return texture;
}

static RwTexture* LoadBlockPunchTexture(const std::string& filename, const uint8_t* embeddedData, size_t embeddedSize)
{
	// 1. Check disk paths
	std::vector<std::string> searchPaths;
	if (Client::gameDir() && strlen(Client::gameDir()) > 0) {
		searchPaths.push_back(std::string(Client::gameDir()) + "SAMP/" + filename);
		searchPaths.push_back(std::string(Client::gameDir()) + filename);
	}
	searchPaths.push_back("/sdcard/Android/data/ren.candacandu.id/files/SAMP/" + filename);
	searchPaths.push_back("SAMP/" + filename);

	for (const auto& path : searchPaths) {
		FILE* f = fopen(path.c_str(), "rb");
		if (f) {
			fclose(f);
			int w = 0, h = 0, comp = 0;
			stbi_uc* decoded = stbi_load(path.c_str(), &w, &h, &comp, 4);
			if (decoded) {
				RwTexture* tex = CreateRwTextureFromRGBA(decoded, w, h);
				stbi_image_free(decoded);
				if (tex) {
					spdlog::info("Loaded BlockPunch texture from disk: {}", path);
					return tex;
				}
			}
		}

		RwImage* rwImg = RtPNGImageRead(path.c_str());
		if (rwImg) {
			RwInt32 w, h, d, flags;
			RwImageFindRasterFormat(rwImg, rwRASTERTYPETEXTURE, &w, &h, &d, &flags);
			RwRaster* raster = RwRasterCreate(w, h, d, flags);
			if (raster) {
				raster = RwRasterSetFromImage(raster, rwImg);
				RwTexture* tex = RwTextureCreate(raster);
				RwImageDestroy(rwImg);
				spdlog::info("Loaded BlockPunch texture via RtPNGImageRead: {}", path);
				return tex;
			}
			RwImageDestroy(rwImg);
		}
	}

	// 2. Fallback to embedded PNG memory buffer
	if (embeddedData && embeddedSize > 0) {
		int w = 0, h = 0, comp = 0;
		stbi_uc* decoded = stbi_load_from_memory(embeddedData, (int)embeddedSize, &w, &h, &comp, 4);
		if (decoded) {
			RwTexture* tex = CreateRwTextureFromRGBA(decoded, w, h);
			stbi_image_free(decoded);
			if (tex) {
				spdlog::info("Loaded BlockPunch texture from embedded assets ({})", filename);
				return tex;
			}
		}
	}

	// 3. Fallback to TXD database
	RwTexture* tex = sa::TextureDatabaseRuntime::GetTexture(filename.c_str());
	if (!tex) tex = LoadTextureFromTxd("samp", filename.c_str());
	return tex;
}

/* BlockPunchButton (Exerenrz Block Punch Button) */

extern BlockPunchController g_blockPunch;

ButtonPanel::BlockPunchButton::BlockPunchButton()
		: Image("samp", "blockpunch")
{
	m_textureNormal = LoadBlockPunchTexture("blockpunch.png", g_blockpunch_png, g_blockpunch_png_size);
	m_textureHover = LoadBlockPunchTexture("blockpunch_hover.png", g_blockpunch_hover_png, g_blockpunch_hover_png_size);
}

bool ButtonPanel::BlockPunchButton::isPressed() const
{
	return g_blockPunch.IsEngaged();
}

bool ButtonPanel::BlockPunchButton::visible()
{
	return canBlock();
}

void ButtonPanel::BlockPunchButton::resetBlockState()
{
	g_blockPunch.ForceRelease();
}

bool ButtonPanel::BlockPunchButton::canBlock()
{
	/* Single source of truth: BlockPunchController */
	return g_blockPunch.IsEnabled() && g_blockPunch.CanBlock();
}

void ButtonPanel::BlockPunchButton::draw(ImGuiRenderer* renderer)
{
	/* PENTING: JANGAN set key di sini. State key dikelola BlockPunchController::Update()
	 * yang dipanggil satu kali per frame dari CPed_ProcessControl (Pad.cpp).
	 * draw() hanya merender visual tombol. */
	if (!canBlock()) {
		return;
	}

	if (!m_textureNormal) {
		m_textureNormal = LoadBlockPunchTexture("blockpunch.png", g_blockpunch_png, g_blockpunch_png_size);
	}
	if (!m_textureHover) {
		m_textureHover = LoadBlockPunchTexture("blockpunch_hover.png", g_blockpunch_hover_png, g_blockpunch_hover_png_size);
	}

	bool pressed = g_blockPunch.IsEngaged();
	RwTexture* pTex = pressed ? (m_textureHover ? m_textureHover : m_textureNormal) : m_textureNormal;
	if (pTex && pTex->raster) {
		renderer->drawImage(absolutePosition(), absolutePosition() + size(), (ImTextureID) pTex->raster);
	}
	else {
		/* Modern HUD fallback for Defend Button (Circular) */
		ImColor bgColor = pressed ? ImColor(220, 50, 50, 200) : ImColor(20, 20, 20, 195);
		ImColor borderColor = pressed ? ImColor(255, 140, 140, 255) : ImColor(0, 0, 0, 255);

		float radius = size().x * 0.5f;
		ImVec2 center = absolutePosition() + ImVec2(radius, radius);

		renderer->drawCircle(center, radius + 2.0f, borderColor, false, 3.0f);
		renderer->drawCircle(center, radius, bgColor, true);

		float fSize = UISettings::fontSize() * 0.55f;
		ImVec2 tSize = renderer->calculateTextSize("DEF", fSize);
		ImVec2 tPos = absolutePosition() + (size() - tSize) * 0.5f;
		renderer->drawText(tPos, ImColor(255, 255, 255, 255), "DEF", true, fSize);
	}

	Widget::draw(renderer);
}

void ButtonPanel::BlockPunchButton::touchPushEvent()
{
	if (canBlock()) {
		g_blockPunch.RequestBlock();
	}
}

void ButtonPanel::BlockPunchButton::touchPopEvent()
{
	g_blockPunch.ReleaseBlock();
}
