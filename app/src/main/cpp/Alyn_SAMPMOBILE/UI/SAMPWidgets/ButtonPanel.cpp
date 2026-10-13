#include "../UI.h"
#include "../../Game/Game.h"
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
			pUI->scoreboard()->setVisible(!pUI->scoreboard()->visible());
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

/* BlockPunchButton (Alyn Block Punch Button) */

ButtonPanel::BlockPunchButton::BlockPunchButton()
		: Image("samp", "blockpunch")
{
	m_bPressed = false;
	m_bWasMoving = false;
	m_textureNormal = LoadBlockPunchTexture("blockpunch.png", g_blockpunch_png, g_blockpunch_png_size);
	m_textureHover = LoadBlockPunchTexture("blockpunch_hover.png", g_blockpunch_hover_png, g_blockpunch_hover_png_size);
}

bool ButtonPanel::BlockPunchButton::visible()
{
	return canBlock();
}

void ButtonPanel::BlockPunchButton::resetBlockState()
{
	if (m_bPressed) {
		m_bPressed = false;
		m_bWasMoving = false;
		LocalPlayerKeys.bKeys[ePadKeys::KEY_HANDBRAKE] = false;
		LocalPlayerKeys.bKeys[ePadKeys::KEY_JUMP] = false;

		CPlayerPed* pPlayerPed = pGame ? pGame->FindPlayerPed() : nullptr;
		if (pPlayerPed) {
			pPlayerPed->ApplyAnimation("fightb_idle", "FIGHT_B", 4.0f, 0, 0, 0, 0, 1);
			if (pPlayerPed->m_ped) {
				pPlayerPed->m_ped->m_pEntLockOnTarget = nullptr;
				if (pPlayerPed->m_ped->m_pPlayerData) {
					pPlayerPed->m_ped->m_pPlayerData->m_bHaveTargetSelected = 0;
				}
			}
		}
	}
}

bool ButtonPanel::BlockPunchButton::canBlock()
{
	if (!pNetGame || !pGame) {
		resetBlockState();
		return false;
	}

	// Sembunyikan saat mode TextDraw selection aktif (seperti tombol native GTA SA)
	if (pNetGame->GetTextDrawPool() && pNetGame->GetTextDrawPool()->GetState()) {
		resetBlockState();
		return false;
	}

	// Sembunyikan saat Dialog, Keyboard, atau Scoreboard terbuka
	if (pUI && (pUI->dialog()->visible() || pUI->keyboard()->visible() || pUI->scoreboard()->visible())) {
		resetBlockState();
		return false;
	}

	// Sembunyikan saat game input disabled
	if (!pGame->IsGameInputEnabled()) {
		resetBlockState();
		return false;
	}

	CPlayerPed* pPlayerPed = pGame->FindPlayerPed();
	if (!pPlayerPed || pPlayerPed->IsDead() || pPlayerPed->IsInVehicle() || pPlayerPed->IsAPassenger()) {
		resetBlockState();
		return false;
	}

	// Only allow defense/block punch when holding melee or unarmed (weapon ID 0 to 15)
	uint8_t weapon = pPlayerPed->GetCurrentWeapon();
	if (weapon > 15) {
		resetBlockState();
		return false;
	}

	return true;
}

void ButtonPanel::BlockPunchButton::draw(ImGuiRenderer* renderer)
{
	if (!canBlock()) {
		resetBlockState();
		return;
	}

	if (m_bPressed) {
		LocalPlayerKeys.bKeys[ePadKeys::KEY_HANDBRAKE] = true;
		LocalPlayerKeys.bKeys[ePadKeys::KEY_JUMP] = true;

		CPlayerPed* pLocalPed = pGame ? pGame->FindPlayerPed() : nullptr;
		if (pLocalPed && pLocalPed->m_ped && GamePool_Ped_GetAt(pLocalPed->m_gtaId))
		{
			// 1. Aim / Lock-on to nearest active remote player (within 15m)
			CPlayerPed* pTargetPed = nullptr;
			float fMinDist = 15.0f;

			if (pNetGame && pNetGame->GetPlayerPool())
			{
				CPlayerPool* pPool = pNetGame->GetPlayerPool();
				RwMatrix matLocal = pLocalPed->m_ped->GetMatrix().ToRwMatrix();

				for (PLAYERID i = 0; i < MAX_PLAYERS; i++)
				{
					if (!pPool->GetSlotState(i)) continue;
					CRemotePlayer* pRemote = pPool->GetAt(i);
					if (!pRemote || !pRemote->IsActive()) continue;

					CPlayerPed* pRemotePed = pRemote->GetPlayerPed();
					if (!pRemotePed || !pRemotePed->m_ped) continue;
					if (pRemotePed->IsDead() || pRemotePed->IsInVehicle()) continue;

					RwMatrix matTarget = pRemotePed->m_ped->GetMatrix().ToRwMatrix();
					float dx = matTarget.pos.x - matLocal.pos.x;
					float dy = matTarget.pos.y - matLocal.pos.y;
					float dz = matTarget.pos.z - matLocal.pos.z;

					if (fabsf(dz) > 4.0f) continue;
					float dist = sqrtf(dx * dx + dy * dy);
					if (dist < fMinDist)
					{
						fMinDist = dist;
						pTargetPed = pRemotePed;
					}
				}
			}

			if (pTargetPed && pTargetPed->m_ped)
			{
				RwMatrix matLocal = pLocalPed->m_ped->GetMatrix().ToRwMatrix();
				RwMatrix matTarget = pTargetPed->m_ped->GetMatrix().ToRwMatrix();
				float dx = matTarget.pos.x - matLocal.pos.x;
				float dy = matTarget.pos.y - matLocal.pos.y;
				float fAngleRad = std::atan2(-dx, dy);
				float fAngleDeg = fAngleRad * 57.2957795f;
				if (fAngleDeg < 0.0f) fAngleDeg += 360.0f;
				if (fAngleDeg >= 360.0f) fAngleDeg -= 360.0f;

				pLocalPed->SetTargetRotation(fAngleDeg);
				pLocalPed->m_ped->m_pEntLockOnTarget = (sa::CEntity*)pTargetPed->m_ped;
				if (pLocalPed->m_ped->m_pPlayerData) {
					pLocalPed->m_ped->m_pPlayerData->m_bHaveTargetSelected = 1;
				}
			}

			// 2. Allow walking / strafing while holding block punch
			bool bMoving = (LocalPlayerKeys.wKeyLR != 0 || LocalPlayerKeys.wKeyUD != 0);
			if (bMoving)
			{
				if (!m_bWasMoving)
				{
					pLocalPed->ApplyAnimation("fightb_idle", "FIGHT_B", 4.0f, 0, 0, 0, 0, 1);
					m_bWasMoving = true;
				}
			}
			else
			{
				if (m_bWasMoving)
				{
					pLocalPed->ApplyAnimation("fightb_block", "FIGHT_B", 4.0f, 1, 0, 0, 0, -1);
					m_bWasMoving = false;
				}
			}
		}
	}

	if (!m_textureNormal) {
		m_textureNormal = LoadBlockPunchTexture("blockpunch.png", g_blockpunch_png, g_blockpunch_png_size);
	}
	if (!m_textureHover) {
		m_textureHover = LoadBlockPunchTexture("blockpunch_hover.png", g_blockpunch_hover_png, g_blockpunch_hover_png_size);
	}

	RwTexture* pTex = m_bPressed ? (m_textureHover ? m_textureHover : m_textureNormal) : m_textureNormal;
	if (pTex && pTex->raster) {
		renderer->drawImage(absolutePosition(), absolutePosition() + size(), (ImTextureID) pTex->raster);
	}
	else {
		// Modern HUD fallback for Defend Button
		ImColor bgColor = m_bPressed ? ImColor(220, 50, 50, 200) : ImColor(25, 25, 25, 175);
		ImColor borderColor = m_bPressed ? ImColor(255, 140, 140, 255) : ImColor(220, 220, 220, 180);

		renderer->drawRect(absolutePosition(), absolutePosition() + size(), bgColor, true);
		renderer->drawRect(absolutePosition(), absolutePosition() + size(), borderColor, false, 2.0f);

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
		m_bPressed = true;
		LocalPlayerKeys.bKeys[ePadKeys::KEY_HANDBRAKE] = true;
		LocalPlayerKeys.bKeys[ePadKeys::KEY_JUMP] = true;

		CPlayerPed* pPlayerPed = pGame ? pGame->FindPlayerPed() : nullptr;
		bool bMoving = (LocalPlayerKeys.wKeyLR != 0 || LocalPlayerKeys.wKeyUD != 0);
		m_bWasMoving = bMoving;
		if (pPlayerPed) {
			if (!bMoving) {
				pPlayerPed->ApplyAnimation("fightb_block", "FIGHT_B", 4.0f, 1, 0, 0, 0, -1);
			} else {
				pPlayerPed->ApplyAnimation("fightb_idle", "FIGHT_B", 4.0f, 0, 0, 0, 0, 1);
			}
		}
	}
}

void ButtonPanel::BlockPunchButton::touchPopEvent()
{
	resetBlockState();
}
