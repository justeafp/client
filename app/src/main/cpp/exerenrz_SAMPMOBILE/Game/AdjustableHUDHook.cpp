/* @exrn:id-exeren-core */
#include "AdjustableHUDHook.h"
#include "Game.h"
#include "Font.h"
#include "Util.h"
#include "BlockPunchController.h"
#include "../UI/UI.h"
#include "../UI/UISettings.h"
#include "../Client.h"
#include "../Memory/include/Memory.h"
#include "../Memory/include/SymUtils.h"
#include <cstdio>
#include <cmath>

extern UI* pUI;

static void** g_ppAdjustableHUD = nullptr;
static ImVec2 g_blockPunchPos = ImVec2(-1.0f, -1.0f);
static float g_blockPunchScale = 1.0f;
static bool g_bBlockPunchEnabled = true;
static bool g_bHasCustomPos = false;
static bool g_bDragging = false;
static int g_dragTouchId = -1;
static ImVec2 g_dragOffset = ImVec2(0.0f, 0.0f);

// Multi-touch & Gesture tracking
static uint32_t g_lastTapTime = 0;
static ImVec2 g_lastTapPos = ImVec2(0.0f, 0.0f);
static bool g_bPinching = false;
static float g_pinchStartDist = 0.0f;
static float g_pinchStartScale = 1.0f;
struct TouchPoint {
	bool active = false;
	ImVec2 pos = ImVec2(0.0f, 0.0f);
};
static TouchPoint g_touches[10];

static inline float ScaleX(float x)
{
	float w = (sa::RsGlobal && sa::RsGlobal->screenWidth > 0) ? (float)sa::RsGlobal->screenWidth : 1920.0f;
	return x * w * (1.0f / 1920.0f);
}

static inline float ScaleY(float y)
{
	float h = (sa::RsGlobal && sa::RsGlobal->screenHeight > 0) ? (float)sa::RsGlobal->screenHeight : 1080.0f;
	return y * h * (1.0f / 1080.0f);
}

struct CVector2D_Native {
	float x;
	float y;
};

struct CRGBA_Native {
	uint8_t r, g, b, a;
};

static void DrawNativeCircle(float centerX, float centerY, float radius, uint8_t r, uint8_t g, uint8_t b, uint8_t a, int segments = 48)
{
	static auto pfnDrawCircle = g_saSym->GetSymbol<void(*)(const CVector2D_Native&, float, const CRGBA_Native&, int)>(
		"_ZN9CSprite2d20DrawCircleAtNearClipERK9CVector2DfRK5CRGBAi"
	);

	if (pfnDrawCircle)
	{
		CVector2D_Native center{ centerX, centerY };
		CRGBA_Native col{ r, g, b, a };
		pfnDrawCircle(center, radius, col, segments);
	}
}

DECL_HOOK(void, CAdjustableHUD_Draw, void* thiz)
{
	CAdjustableHUD_Draw(thiz);
	AdjustableHUDHook::onDraw();
}

DECL_HOOK(void, CAdjustableHUD_SaveToDisk, void* thiz)
{
	CAdjustableHUD_SaveToDisk(thiz);
	AdjustableHUDHook::saveSettings();

	typedef void (*RepositionAdjustableWidgets_t)();
	static auto pfnReposition = g_saSym->GetSymbol<RepositionAdjustableWidgets_t>("_ZN15CTouchInterface27RepositionAdjustableWidgetsEv");
	if (pfnReposition)
	{
		pfnReposition();
	}
}


DECL_HOOK(void, CAdjustableHUD_RestoreDefaults, void* thiz)
{
	CAdjustableHUD_RestoreDefaults(thiz);
	AdjustableHUDHook::restoreDefaults();
}

void AdjustableHUDHook::install()
{
	spdlog::info("Installing CAdjustableHUD hooks for Change Button Control...");

	HOOK("_ZN14CAdjustableHUD4DrawEv", CAdjustableHUD_Draw);
	HOOK("_ZN14CAdjustableHUD10SaveToDiskEv", CAdjustableHUD_SaveToDisk);
	HOOK("_ZN14CAdjustableHUD15RestoreDefaultsEv", CAdjustableHUD_RestoreDefaults);
}

bool AdjustableHUDHook::isActive()
{
	if (!g_ppAdjustableHUD)
	{
		g_ppAdjustableHUD = g_saSym->GetSymbol<void**>("_ZN14CAdjustableHUD11m_pInstanceE");
	}
	return (g_ppAdjustableHUD != nullptr && *g_ppAdjustableHUD != nullptr);
}

bool AdjustableHUDHook::isOnFootTab()
{
	if (!isActive()) return true;
	// Mode 1 = On Foot Controls, Mode 2 = In Vehicle Controls
	int mode = *(int*)(*g_ppAdjustableHUD);
	return (mode != 2);
}

float AdjustableHUDHook::getBlockPunchScale()
{
	if (g_blockPunchScale < 0.4f || g_blockPunchScale > 2.5f) {
		g_blockPunchScale = 1.0f;
	}
	return g_blockPunchScale;
}

void AdjustableHUDHook::setBlockPunchScale(float scale)
{
	if (scale < 0.5f) scale = 0.5f;
	if (scale > 2.0f) scale = 2.0f;
	g_blockPunchScale = scale;

	ImVec2 newSize = getBlockPunchSize();
	if (pUI && pUI->blockPunchButton())
	{
		pUI->blockPunchButton()->setSize(newSize);
	}
}

ImVec2 AdjustableHUDHook::getBlockPunchSize()
{
	float btnBase = UISettings::buttonVoiceSize().y;
	if (btnBase <= 0.0f) btnBase = ScaleY(65.0f);
	float curScale = getBlockPunchScale();
	return ImVec2(btnBase * curScale, btnBase * curScale);
}

ImVec2 AdjustableHUDHook::getBlockPunchPos()
{
	if (!g_bHasCustomPos || g_blockPunchPos.x < 0.0f || g_blockPunchPos.y < 0.0f)
	{
		// Posisi default: di samping kiri tombol voice
		g_blockPunchPos = UISettings::buttonVoicePos() + ImVec2(ScaleX(-120.0f), 0.0f);
	}
	return g_blockPunchPos;
}

void AdjustableHUDHook::setBlockPunchPos(const ImVec2& pos)
{
	g_blockPunchPos = pos;
	g_bHasCustomPos = true;
	if (pUI && pUI->blockPunchButton())
	{
		pUI->blockPunchButton()->setPosition(g_blockPunchPos);
	}
}

bool AdjustableHUDHook::getBlockPunchEnabled()
{
	return g_bBlockPunchEnabled;
}

void AdjustableHUDHook::setBlockPunchEnabled(bool enabled)
{
	g_bBlockPunchEnabled = enabled;
	BlockPunchController::SetEnabled(enabled);
	if (enabled)
	{
		spdlog::info("AdjustableHUD: BlockPunch ENABLED");
	}
	else
	{
		spdlog::info("AdjustableHUD: BlockPunch DISABLED");
	}
}

void AdjustableHUDHook::loadSettings()
{
	getBlockPunchSize();
	getBlockPunchPos();

	if (!Client::gameDir()) return;

	char path[512];
	snprintf(path, sizeof(path), "%sSAMP/custom_buttons.ini", Client::gameDir());

	FILE* f = fopen(path, "r");
	if (f)
	{
		char line[128];
		float x = -1.0f, y = -1.0f, scale = 1.0f;
		int custom = 0;
		int enabled = 1;
		while (fgets(line, sizeof(line), f))
		{
			sscanf(line, "pos_x=%f", &x);
			sscanf(line, "pos_y=%f", &y);
			sscanf(line, "scale=%f", &scale);
			sscanf(line, "custom=%d", &custom);
			sscanf(line, "enabled=%d", &enabled);
		}
		fclose(f);

		g_bBlockPunchEnabled = (enabled != 0);
		BlockPunchController::SetEnabled(g_bBlockPunchEnabled);

		if (custom == 1 && x >= 0.0f && y >= 0.0f)
		{
			g_blockPunchPos = ImVec2(x, y);
			g_bHasCustomPos = true;
			if (scale >= 0.4f && scale <= 2.5f) {
				g_blockPunchScale = scale;
			}
			if (pUI && pUI->blockPunchButton())
			{
				pUI->blockPunchButton()->setPosition(g_blockPunchPos);
				pUI->blockPunchButton()->setSize(getBlockPunchSize());
			}
			spdlog::info("AdjustableHUD: Loaded custom BlockPunch pos: ({}, {}) scale: {} enabled: {}", x, y, g_blockPunchScale, g_bBlockPunchEnabled);
		}
	}
}

void AdjustableHUDHook::saveSettings()
{
	if (!Client::gameDir()) return;

	char path[512];
	snprintf(path, sizeof(path), "%sSAMP/custom_buttons.ini", Client::gameDir());

	FILE* f = fopen(path, "w");
	if (f)
	{
		fprintf(f, "[BlockPunch]\n");
		fprintf(f, "pos_x=%.2f\n", g_blockPunchPos.x);
		fprintf(f, "pos_y=%.2f\n", g_blockPunchPos.y);
		fprintf(f, "scale=%.2f\n", g_blockPunchScale);
		fprintf(f, "enabled=%d\n", g_bBlockPunchEnabled ? 1 : 0);
		fprintf(f, "custom=1\n");
		fclose(f);
		spdlog::info("AdjustableHUD: Successfully saved BlockPunch pos (%.2f, %.2f) scale %.2f enabled %d to %s",
			g_blockPunchPos.x, g_blockPunchPos.y, g_blockPunchScale, g_bBlockPunchEnabled ? 1 : 0, path);
	}
}

void AdjustableHUDHook::restoreDefaults()
{
	g_bHasCustomPos = false;
	g_blockPunchScale = 1.0f;
	g_bBlockPunchEnabled = true;
	BlockPunchController::SetEnabled(true);
	g_blockPunchPos = UISettings::buttonVoicePos() + ImVec2(ScaleX(-120.0f), 0.0f);
	if (pUI && pUI->blockPunchButton())
	{
		pUI->blockPunchButton()->setPosition(g_blockPunchPos);
		pUI->blockPunchButton()->setSize(getBlockPunchSize());
	}

	if (Client::gameDir())
	{
		char path[512];
		snprintf(path, sizeof(path), "%sSAMP/custom_buttons.ini", Client::gameDir());
		remove(path);
	}
	spdlog::info("AdjustableHUD: Restored BlockPunch position, size and enabled state to default!");
}

bool AdjustableHUDHook::onTouchEvent(int type, int num, int posX, int posY)
{
	if (!isActive() || !isOnFootTab()) return false;

	if (num >= 0 && num < 10)
	{
		if (type == 2) {
			g_touches[num].active = true;
			g_touches[num].pos = ImVec2((float)posX, (float)posY);
		} else if (type == 3) {
			g_touches[num].pos = ImVec2((float)posX, (float)posY);
		} else if (type == 1) {
			g_touches[num].active = false;
		}
	}

	ImVec2 pos = getBlockPunchPos();
	ImVec2 size = getBlockPunchSize();
	float radius = size.x * 0.5f;
	float centerX = pos.x + radius;
	float centerY = pos.y + radius;

	// Circular Hit-Testing dengan toleransi padding
	float dx = (float)posX - centerX;
	float dy = (float)posY - centerY;
	float touchRadius = radius + 25.0f;
	bool inside = ((dx * dx + dy * dy) <= (touchRadius * touchRadius));

	// Hit-test area toggle ON/OFF (lingkaran di bawah tombol DEF)
	float toggleR = size.x * 0.28f;
	float toggleCY = pos.y + size.y + ScaleY(52.0f) + toggleR;
	float tdx = (float)posX - centerX;
	float tdy = (float)posY - toggleCY;
	bool insideToggle = ((tdx * tdx + tdy * tdy) <= ((toggleR + 15.0f) * (toggleR + 15.0f)));

	// 1. Pinch-to-zoom detection (2 fingers on screen)
	int activeCount = 0;
	int idx0 = -1, idx1 = -1;
	for (int i = 0; i < 10; i++) {
		if (g_touches[i].active) {
			if (activeCount == 0) idx0 = i;
			else if (activeCount == 1) idx1 = i;
			activeCount++;
		}
	}

	if (activeCount == 2 && idx0 != -1 && idx1 != -1)
	{
		float p1x = g_touches[idx0].pos.x;
		float p1y = g_touches[idx0].pos.y;
		float p2x = g_touches[idx1].pos.x;
		float p2y = g_touches[idx1].pos.y;
		float dist = sqrtf((p1x - p2x) * (p1x - p2x) + (p1y - p2y) * (p1y - p2y));

		// Check if at least one finger is near the button
		float d0 = sqrtf((p1x - centerX) * (p1x - centerX) + (p1y - centerY) * (p1y - centerY));
		float d1 = sqrtf((p2x - centerX) * (p2x - centerX) + (p2y - centerY) * (p2y - centerY));

		if (d0 < touchRadius * 2.0f || d1 < touchRadius * 2.0f)
		{
			if (!g_bPinching) {
				g_bPinching = true;
				g_pinchStartDist = dist > 10.0f ? dist : 10.0f;
				g_pinchStartScale = getBlockPunchScale();
			} else if (g_pinchStartDist > 10.0f) {
				float factor = dist / g_pinchStartDist;
				setBlockPunchScale(g_pinchStartScale * factor);
			}
			return true;
		}
	}
	else
	{
		g_bPinching = false;
	}

	if (type == 2) // Push / Touch Down
	{
		// Ketuk area toggle ON/OFF di bawah tombol DEF
		if (insideToggle)
		{
			setBlockPunchEnabled(!getBlockPunchEnabled());
			spdlog::info("AdjustableHUD: BlockPunch toggled -> {}", getBlockPunchEnabled() ? "ON" : "OFF");
			return true;
		}

		if (inside)
		{
			// Double-Tap to cycle button size!
			// 0.8x (Kecil) -> 1.0x (Normal) -> 1.25x (Besar) -> 1.5x (Ekstra Besar)
			uint32_t now = GetTickCount();
			float tapDist = sqrtf(((float)posX - g_lastTapPos.x) * ((float)posX - g_lastTapPos.x) +
			                      ((float)posY - g_lastTapPos.y) * ((float)posY - g_lastTapPos.y));

			if ((now - g_lastTapTime) < 350 && tapDist < 60.0f)
			{
				float curScale = getBlockPunchScale();
				float nextScale = 1.0f;
				if (curScale < 0.9f) {
					nextScale = 1.0f;     // Normal
				} else if (curScale < 1.15f) {
					nextScale = 1.25f;    // Besar
				} else if (curScale < 1.4f) {
					nextScale = 1.50f;    // Ekstra Besar
				} else {
					nextScale = 0.80f;    // Kecil
				}
				setBlockPunchScale(nextScale);
				g_lastTapTime = 0;
				spdlog::info("AdjustableHUD: Double-tapped BlockPunch! New scale: {}", nextScale);
			}
			else
			{
				g_lastTapTime = now;
				g_lastTapPos = ImVec2((float)posX, (float)posY);
			}

			g_bDragging = true;
			g_dragTouchId = num;
			g_dragOffset = ImVec2(posX - pos.x, posY - pos.y);
			return true;
		}
	}
	else if (type == 3) // Move / Drag
	{
		if (g_bDragging && g_dragTouchId == num && !g_bPinching)
		{
			float newX = posX - g_dragOffset.x;
			float newY = posY - g_dragOffset.y;

			float screenW = (float)sa::RsGlobal->screenWidth;
			float screenH = (float)sa::RsGlobal->screenHeight;
			float btnD = radius * 2.0f;

			// Batasi agar tombol tidak keluar dari layar HP
			if (newX < 10.0f) newX = 10.0f;
			if (newX > screenW - btnD - 10.0f) newX = screenW - btnD - 10.0f;
			if (newY < 10.0f) newY = 10.0f;
			if (newY > screenH - btnD - 10.0f) newY = screenH - btnD - 10.0f;

			g_blockPunchPos = ImVec2(newX, newY);
			g_bHasCustomPos = true;

			if (pUI && pUI->blockPunchButton())
			{
				pUI->blockPunchButton()->setPosition(g_blockPunchPos);
			}
			return true;
		}
	}
	else if (type == 1) // Pop / Touch Up
	{
		if (g_bDragging && g_dragTouchId == num)
		{
			g_bDragging = false;
			g_dragTouchId = -1;
			return true;
		}
	}

	return false;
}

void AdjustableHUDHook::onDraw()
{
	// Hanya gambar saat menu aktif dan tab ON FOOT CONTROLS sedang aktif
	if (!isActive() || !isOnFootTab()) return;

	ImVec2 pos = getBlockPunchPos();
	ImVec2 size = getBlockPunchSize();
	float radius = size.x * 0.5f;
	float centerX = pos.x + radius;
	float centerY = pos.y + radius;

	// 1. Lingkaran Border Luar (Outer Circular Ring)
	// Jika sedang disentuh/drag/pinch: Highlight Kuning Menyala (255, 230, 0)
	// Jika diam: Hitam Pekat Tegas Khas Tombol GTA SA (0, 0, 0)
	bool isHighlight = g_bDragging || g_bPinching;
	uint8_t br = isHighlight ? 255 : 0;
	uint8_t bg = isHighlight ? 230 : 0;
	uint8_t bb = isHighlight ? 0 : 0;
	uint8_t ba = isHighlight ? 255 : 255;
	DrawNativeCircle(centerX, centerY, radius + 3.5f, br, bg, bb, ba, 48);

	// 2. Lingkaran Utama Tombol (Inner Circle Body)
	// Warna hitam pekat transparan identik dengan tombol GTA SA
	DrawNativeCircle(centerX, centerY, radius, 12, 12, 12, 225, 48);

	// 3. Ikon Tombol Block Punch (Crossed Fists / Shield Texture)
	RwTexture* pTex = nullptr;
	if (pUI && pUI->blockPunchButton())
	{
		pTex = pUI->blockPunchButton()->getNormalTexture();
	}

	if (pTex)
	{
		// Render texture asli dengan padding proporsional di dalam bulatan
		float pad = radius * 0.22f;
		sa::CRect rect;
		rect.left = pos.x + pad;
		rect.bottom = pos.y + pad;
		rect.right = pos.x + size.x - pad;
		rect.top = pos.y + size.y - pad;

		static float uv_normal[8] = {
			0.0f, 0.0f,
			1.0f, 0.0f,
			0.0f, 1.0f,
			1.0f, 1.0f
		};
		DrawTextureUV(pTex, &rect, 0xFFFFFFFF, uv_normal);
	}
	else
	{
		// Fallback teks DEF jika tekstur belum termuat
		RGBA textColor(255, 255, 255, 255);
		CFont::SetColor(&textColor);
		CFont::SetScale(ScaleX(0.72f * g_blockPunchScale), ScaleY(0.95f * g_blockPunchScale));
		CFont::SetJustify(0);
		CFont::SetOrientation(0); // Centered
		CFont::SetFontStyle(1);
		CFont::SetEdge(1);
		CFont::PrintString(centerX, centerY - ScaleY(10.0f * g_blockPunchScale), "DEF");
	}

	// 4. Petunjuk Interaktif saat tombol di-highlight / disentuh
	if (isHighlight)
	{
		char szScaleText[48];
		snprintf(szScaleText, sizeof(szScaleText), "DEF: %.0f%% (Ketuk 2x / Pinch)", g_blockPunchScale * 100.0f);
		RGBA hintColor(255, 235, 60, 255);
		CFont::SetColor(&hintColor);
		CFont::SetScale(ScaleX(0.48f), ScaleY(0.65f));
		CFont::SetJustify(0);
		CFont::SetOrientation(0); // Centered
		CFont::SetFontStyle(1);
		CFont::SetEdge(1);
		CFont::PrintString(centerX, pos.y + size.y + ScaleY(6.0f), szScaleText);
	}

	// 5. Tombol Toggle ON/OFF Block Punch (custom loadout setting di HUD GTA)
	{
		float toggleR = size.x * 0.28f;
		float toggleCY = pos.y + size.y + ScaleY(52.0f) + toggleR;
		bool on = g_bBlockPunchEnabled;
		uint8_t pr = on ? 40 : 60, pg = on ? 167 : 60, pb = on ? 69 : 60, pa = 235;
		// Lingkaran indikator toggle (hanya pakai symbol DrawCircle yang sudah terbukti)
		DrawNativeCircle(centerX, toggleCY, toggleR + 3.0f, 0, 0, 0, 255, 32);
		DrawNativeCircle(centerX, toggleCY, toggleR, pr, pg, pb, pa, 32);

		// Label ON / OFF di dalam lingkaran
		RGBA labelColor(255, 255, 255, 255);
		CFont::SetColor(&labelColor);
		CFont::SetScale(ScaleX(0.42f), ScaleY(0.58f));
		CFont::SetJustify(0);
		CFont::SetOrientation(0);
		CFont::SetFontStyle(1);
		CFont::SetEdge(1);
		CFont::PrintString(centerX, toggleCY - ScaleY(14.0f), on ? "ON" : "OFF");
	}
}
