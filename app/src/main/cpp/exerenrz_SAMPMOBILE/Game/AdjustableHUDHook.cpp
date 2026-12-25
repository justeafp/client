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

enum HudTarget {
	TARGET_BLOCK_PUNCH = 0,
	TARGET_VOICE = 1,
	TARGET_PASSENGER = 2,
	TARGET_COUNT = 3
};

struct ButtonLayout {
	ImVec2 pos = ImVec2(-1.0f, -1.0f);
	float scale = 1.0f;
	bool custom = false;
};

static ButtonLayout g_layouts[TARGET_COUNT];
static bool g_bBlockPunchEnabled = true;
static bool g_bDragging = false;
static int g_dragTouchId = -1;
static int g_dragTarget = -1;
static ImVec2 g_dragOffset = ImVec2(0.0f, 0.0f);

static uint32_t g_lastTapTime = 0;
static ImVec2 g_lastTapPos = ImVec2(0.0f, 0.0f);
static int g_lastTapTarget = -1;
static bool g_bPinching = false;
static int g_pinchTarget = -1;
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

static ImVec2 DefaultPosFor(int target)
{
	ImVec2 base = UISettings::buttonVoicePos();
	if (target == TARGET_BLOCK_PUNCH) {
		return base + ImVec2(ScaleX(-120.0f), 0.0f);
	}
	if (target == TARGET_VOICE) {
		return base;
	}
	return base + ImVec2(ScaleX(150.0f), 0.0f);
}

static ImVec2 BaseSizeFor(int target)
{
	if (target == TARGET_BLOCK_PUNCH) {
		float btnBase = UISettings::buttonVoiceSize().y;
		if (btnBase <= 0.0f) btnBase = ScaleY(65.0f);
		return ImVec2(btnBase, btnBase);
	}
	ImVec2 sz = UISettings::buttonVoiceSize();
	if (sz.x <= 0.0f || sz.y <= 0.0f) {
		sz = ImVec2(ScaleX(65.0f), ScaleY(65.0f));
	}
	return sz;
}

static float GetScaleFor(int target)
{
	ButtonLayout& layout = g_layouts[target];
	if (!std::isfinite(layout.scale) || layout.scale < 0.4f || layout.scale > 2.5f) {
		layout.scale = 1.0f;
	}
	return layout.scale;
}

static ImVec2 GetPosFor(int target)
{
	ButtonLayout& layout = g_layouts[target];
	if (!layout.custom || layout.pos.x < 0.0f || layout.pos.y < 0.0f) {
		layout.pos = DefaultPosFor(target);
	}
	return layout.pos;
}

static ImVec2 GetSizeFor(int target)
{
	ImVec2 base = BaseSizeFor(target);
	float scale = GetScaleFor(target);
	return ImVec2(base.x * scale, base.y * scale);
}

static Widget* WidgetForTarget(int target)
{
	if (!pUI) return nullptr;
	if (target == TARGET_BLOCK_PUNCH) return pUI->blockPunchButton();
	if (target == TARGET_VOICE) return pUI->voicebutton();
	if (target == TARGET_PASSENGER) return pUI->passengerButton();
	return nullptr;
}

static void ApplyLayout(int target)
{
	Widget* widget = WidgetForTarget(target);
	if (!widget) return;
	widget->setFixedSize(GetSizeFor(target));
	widget->setPosition(GetPosFor(target));
}

static void ApplyAllLayouts()
{
	for (int i = 0; i < TARGET_COUNT; i++) {
		ApplyLayout(i);
	}
}

static void SetScaleFor(int target, float scale)
{
	if (scale < 0.5f) scale = 0.5f;
	if (scale > 2.0f) scale = 2.0f;
	g_layouts[target].scale = scale;
	ApplyLayout(target);
}

static void SetPosFor(int target, const ImVec2& pos)
{
	g_layouts[target].pos = pos;
	g_layouts[target].custom = true;
	ApplyLayout(target);
}

static bool HitTestTarget(int target, float posX, float posY)
{
	ImVec2 pos = GetPosFor(target);
	ImVec2 size = GetSizeFor(target);
	if (target == TARGET_BLOCK_PUNCH) {
		float radius = size.x * 0.5f;
		float centerX = pos.x + radius;
		float centerY = pos.y + radius;
		float dx = posX - centerX;
		float dy = posY - centerY;
		float touchRadius = radius + 25.0f;
		return (dx * dx + dy * dy) <= (touchRadius * touchRadius);
	}
	const float pad = 20.0f;
	return posX >= pos.x - pad && posX <= pos.x + size.x + pad &&
	       posY >= pos.y - pad && posY <= pos.y + size.y + pad;
}

static bool HitBlockPunchToggle(float posX, float posY)
{
	ImVec2 pos = GetPosFor(TARGET_BLOCK_PUNCH);
	ImVec2 size = GetSizeFor(TARGET_BLOCK_PUNCH);
	float radius = size.x * 0.5f;
	float centerX = pos.x + radius;
	float toggleR = size.x * 0.28f;
	float toggleCY = pos.y + size.y + ScaleY(52.0f) + toggleR;
	float tdx = posX - centerX;
	float tdy = posY - toggleCY;
	return (tdx * tdx + tdy * tdy) <= ((toggleR + 15.0f) * (toggleR + 15.0f));
}

static int FindTargetAt(float posX, float posY)
{
	int best = -1;
	float bestDist = 1e9f;
	for (int i = 0; i < TARGET_COUNT; i++) {
		if (!HitTestTarget(i, posX, posY)) continue;
		ImVec2 pos = GetPosFor(i);
		ImVec2 size = GetSizeFor(i);
		float cx = pos.x + size.x * 0.5f;
		float cy = pos.y + size.y * 0.5f;
		float dx = posX - cx;
		float dy = posY - cy;
		float dist = dx * dx + dy * dy;
		if (dist < bestDist) {
			bestDist = dist;
			best = i;
		}
	}
	return best;
}

static float NextScaleAfter(float current)
{
	if (current < 0.9f) return 1.0f;
	if (current < 1.15f) return 1.25f;
	if (current < 1.4f) return 1.5f;
	return 0.8f;
}

static const char* TargetName(int target)
{
	if (target == TARGET_BLOCK_PUNCH) return "DEF";
	if (target == TARGET_VOICE) return "VOICE";
	return "PASSENGER";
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
	return GetScaleFor(TARGET_BLOCK_PUNCH);
}

void AdjustableHUDHook::setBlockPunchScale(float scale)
{
	SetScaleFor(TARGET_BLOCK_PUNCH, scale);
}

ImVec2 AdjustableHUDHook::getBlockPunchSize()
{
	return GetSizeFor(TARGET_BLOCK_PUNCH);
}

ImVec2 AdjustableHUDHook::getBlockPunchPos()
{
	return GetPosFor(TARGET_BLOCK_PUNCH);
}

void AdjustableHUDHook::setBlockPunchPos(const ImVec2& pos)
{
	SetPosFor(TARGET_BLOCK_PUNCH, pos);
}

bool AdjustableHUDHook::getBlockPunchEnabled()
{
	return g_bBlockPunchEnabled;
}

ImVec2 AdjustableHUDHook::getVoicePos()
{
	return GetPosFor(TARGET_VOICE);
}

ImVec2 AdjustableHUDHook::getVoiceSize()
{
	return GetSizeFor(TARGET_VOICE);
}

ImVec2 AdjustableHUDHook::getPassengerPos()
{
	return GetPosFor(TARGET_PASSENGER);
}

ImVec2 AdjustableHUDHook::getPassengerSize()
{
	return GetSizeFor(TARGET_PASSENGER);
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
	for (int i = 0; i < TARGET_COUNT; i++) {
		g_layouts[i].custom = false;
		g_layouts[i].scale = 1.0f;
		g_layouts[i].pos = ImVec2(-1.0f, -1.0f);
	}
	g_bBlockPunchEnabled = true;

	if (Client::gameDir())
	{
		char path[512];
		snprintf(path, sizeof(path), "%sSAMP/custom_buttons.ini", Client::gameDir());

		FILE* f = fopen(path, "r");
		if (f)
		{
			char line[160];
			char section[64] = "";
			float tmpX[TARGET_COUNT] = {-1.0f, -1.0f, -1.0f};
			float tmpY[TARGET_COUNT] = {-1.0f, -1.0f, -1.0f};
			float tmpScale[TARGET_COUNT] = {1.0f, 1.0f, 1.0f};
			int tmpCustom[TARGET_COUNT] = {0, 0, 0};
			int blockEnabled = 1;

			while (fgets(line, sizeof(line), f))
			{
				if (line[0] == '[') {
					if (sscanf(line, "[%63[^]]]", section) != 1) {
						section[0] = '\0';
					}
					continue;
				}

				int target = TARGET_BLOCK_PUNCH;
				if (strcmp(section, "Voice") == 0) target = TARGET_VOICE;
				else if (strcmp(section, "Passenger") == 0) target = TARGET_PASSENGER;

				float value = 0.0f;
				int intValue = 0;
				if (sscanf(line, "pos_x=%f", &value) == 1) tmpX[target] = value;
				else if (sscanf(line, "pos_y=%f", &value) == 1) tmpY[target] = value;
				else if (sscanf(line, "scale=%f", &value) == 1) tmpScale[target] = value;
				else if (sscanf(line, "custom=%d", &intValue) == 1) tmpCustom[target] = intValue;
				else if (sscanf(line, "enabled=%d", &intValue) == 1 && target == TARGET_BLOCK_PUNCH) blockEnabled = intValue;
			}
			fclose(f);

			g_bBlockPunchEnabled = (blockEnabled != 0);
			for (int i = 0; i < TARGET_COUNT; i++) {
				if (tmpCustom[i] == 1 && tmpX[i] >= 0.0f && tmpY[i] >= 0.0f) {
					g_layouts[i].custom = true;
					g_layouts[i].pos = ImVec2(tmpX[i], tmpY[i]);
					if (tmpScale[i] >= 0.4f && tmpScale[i] <= 2.5f) {
						g_layouts[i].scale = tmpScale[i];
					}
				}
			}
			spdlog::info("AdjustableHUD: Loaded layouts DEF=({},{} x{}), VOICE=({},{} x{}), PASSENGER=({},{} x{}) enabled={}",
				GetPosFor(TARGET_BLOCK_PUNCH).x, GetPosFor(TARGET_BLOCK_PUNCH).y, GetScaleFor(TARGET_BLOCK_PUNCH),
				GetPosFor(TARGET_VOICE).x, GetPosFor(TARGET_VOICE).y, GetScaleFor(TARGET_VOICE),
				GetPosFor(TARGET_PASSENGER).x, GetPosFor(TARGET_PASSENGER).y, GetScaleFor(TARGET_PASSENGER),
				g_bBlockPunchEnabled);
		}
	}
	BlockPunchController::SetEnabled(g_bBlockPunchEnabled);
	ApplyAllLayouts();
}

void AdjustableHUDHook::saveSettings()
{
	if (!Client::gameDir()) return;

	char path[512];
	snprintf(path, sizeof(path), "%sSAMP/custom_buttons.ini", Client::gameDir());

	FILE* f = fopen(path, "w");
	if (f)
	{
		ImVec2 blockPos = GetPosFor(TARGET_BLOCK_PUNCH);
		ImVec2 voicePos = GetPosFor(TARGET_VOICE);
		ImVec2 passengerPos = GetPosFor(TARGET_PASSENGER);
		fprintf(f, "[BlockPunch]\n");
		fprintf(f, "pos_x=%.2f\n", blockPos.x);
		fprintf(f, "pos_y=%.2f\n", blockPos.y);
		fprintf(f, "scale=%.2f\n", GetScaleFor(TARGET_BLOCK_PUNCH));
		fprintf(f, "enabled=%d\n", g_bBlockPunchEnabled ? 1 : 0);
		fprintf(f, "custom=1\n");
		fprintf(f, "[Voice]\n");
		fprintf(f, "pos_x=%.2f\n", voicePos.x);
		fprintf(f, "pos_y=%.2f\n", voicePos.y);
		fprintf(f, "scale=%.2f\n", GetScaleFor(TARGET_VOICE));
		fprintf(f, "custom=1\n");
		fprintf(f, "[Passenger]\n");
		fprintf(f, "pos_x=%.2f\n", passengerPos.x);
		fprintf(f, "pos_y=%.2f\n", passengerPos.y);
		fprintf(f, "scale=%.2f\n", GetScaleFor(TARGET_PASSENGER));
		fprintf(f, "custom=1\n");
		fclose(f);
		spdlog::info("AdjustableHUD: Successfully saved DEF/VOICE/PASSENGER layouts to %s", path);
	}
}

void AdjustableHUDHook::restoreDefaults()
{
	for (int i = 0; i < TARGET_COUNT; i++) {
		g_layouts[i].custom = false;
		g_layouts[i].scale = 1.0f;
		g_layouts[i].pos = ImVec2(-1.0f, -1.0f);
	}
	g_bBlockPunchEnabled = true;
	BlockPunchController::SetEnabled(true);
	ApplyAllLayouts();

	if (Client::gameDir())
	{
		char path[512];
		snprintf(path, sizeof(path), "%sSAMP/custom_buttons.ini", Client::gameDir());
		remove(path);
	}
	spdlog::info("AdjustableHUD: Restored DEF, VOICE and PASSENGER position, size and enabled state to default!");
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

	int activeCount = 0;
	int idx0 = -1, idx1 = -1;
	for (int i = 0; i < 10; i++) {
		if (g_touches[i].active) {
			if (activeCount == 0) idx0 = i;
			else if (activeCount == 1) idx1 = i;
			activeCount++;
		}
	}

	if (activeCount >= 2 && idx0 != -1 && idx1 != -1)
	{
		float p1x = g_touches[idx0].pos.x;
		float p1y = g_touches[idx0].pos.y;
		float p2x = g_touches[idx1].pos.x;
		float p2y = g_touches[idx1].pos.y;
		float dist = sqrtf((p1x - p2x) * (p1x - p2x) + (p1y - p2y) * (p1y - p2y));

		int target = -1;
		float bestDist = 1e9f;
		for (int i = 0; i < TARGET_COUNT; i++) {
			ImVec2 pos = GetPosFor(i);
			ImVec2 size = GetSizeFor(i);
			float cx = pos.x + size.x * 0.5f;
			float cy = pos.y + size.y * 0.5f;
			float radius = fmaxf(size.x, size.y) * 0.5f + 60.0f;
			float d0 = sqrtf((p1x - cx) * (p1x - cx) + (p1y - cy) * (p1y - cy));
			float d1 = sqrtf((p2x - cx) * (p2x - cx) + (p2y - cy) * (p2y - cy));
			float minD = fminf(d0, d1);
			if (minD < radius && minD < bestDist) {
				bestDist = minD;
				target = i;
			}
		}

		if (target >= 0)
		{
			if (!g_bPinching || g_pinchTarget != target) {
				g_bPinching = true;
				g_pinchTarget = target;
				g_pinchStartDist = dist > 10.0f ? dist : 10.0f;
				g_pinchStartScale = GetScaleFor(target);
				g_bDragging = false;
				g_dragTarget = -1;
				g_dragTouchId = -1;
			} else if (g_pinchStartDist > 10.0f) {
				float factor = dist / g_pinchStartDist;
				SetScaleFor(target, g_pinchStartScale * factor);
			}
			return true;
		}
		g_bPinching = false;
		g_pinchTarget = -1;
		return true;
	}
	else
	{
		g_bPinching = false;
		g_pinchTarget = -1;
	}

	if (type == 2)
	{
		if (HitBlockPunchToggle((float)posX, (float)posY))
		{
			setBlockPunchEnabled(!getBlockPunchEnabled());
			spdlog::info("AdjustableHUD: BlockPunch toggled -> {}", getBlockPunchEnabled() ? "ON" : "OFF");
			return true;
		}

		int target = FindTargetAt((float)posX, (float)posY);
		if (target >= 0)
		{
			uint32_t now = GetTickCount();
			float tapDist = sqrtf(((float)posX - g_lastTapPos.x) * ((float)posX - g_lastTapPos.x) +
			                      ((float)posY - g_lastTapPos.y) * ((float)posY - g_lastTapPos.y));

			if (g_lastTapTarget == target && (now - g_lastTapTime) < 350 && tapDist < 60.0f)
			{
				float nextScale = NextScaleAfter(GetScaleFor(target));
				SetScaleFor(target, nextScale);
				g_lastTapTime = 0;
				g_lastTapTarget = -1;
				spdlog::info("AdjustableHUD: Double-tapped {}! New scale: {}", TargetName(target), nextScale);
			}
			else
			{
				g_lastTapTime = now;
				g_lastTapPos = ImVec2((float)posX, (float)posY);
				g_lastTapTarget = target;
			}

			ImVec2 pos = GetPosFor(target);
			g_bDragging = true;
			g_dragTarget = target;
			g_dragTouchId = num;
			g_dragOffset = ImVec2((float)posX - pos.x, (float)posY - pos.y);
			return true;
		}
	}
	else if (type == 3)
	{
		if (g_bDragging && g_dragTouchId == num && !g_bPinching && g_dragTarget >= 0)
		{
			ImVec2 size = GetSizeFor(g_dragTarget);
			float newX = (float)posX - g_dragOffset.x;
			float newY = (float)posY - g_dragOffset.y;

			float screenW = (sa::RsGlobal && sa::RsGlobal->screenWidth > 0) ? (float)sa::RsGlobal->screenWidth : 1920.0f;
			float screenH = (sa::RsGlobal && sa::RsGlobal->screenHeight > 0) ? (float)sa::RsGlobal->screenHeight : 1080.0f;

			if (newX < 10.0f) newX = 10.0f;
			if (newX > screenW - size.x - 10.0f) newX = screenW - size.x - 10.0f;
			if (newY < 10.0f) newY = 10.0f;
			if (newY > screenH - size.y - 10.0f) newY = screenH - size.y - 10.0f;

			SetPosFor(g_dragTarget, ImVec2(newX, newY));
			return true;
		}
	}
	else if (type == 1)
	{
		if (g_bPinching) {
			return true;
		}
		if (g_bDragging && g_dragTouchId == num)
		{
			g_bDragging = false;
			g_dragTouchId = -1;
			g_dragTarget = -1;
			return true;
		}
	}

	return false;
}

void AdjustableHUDHook::onDraw()
{
	if (!isActive() || !isOnFootTab()) return;

	for (int target = 0; target < TARGET_COUNT; target++)
	{
		ImVec2 pos = GetPosFor(target);
		ImVec2 size = GetSizeFor(target);
		float radius = fmaxf(size.x, size.y) * 0.5f;
		float centerX = pos.x + size.x * 0.5f;
		float centerY = pos.y + size.y * 0.5f;
		bool isHighlight = (g_bDragging && g_dragTarget == target) || (g_bPinching && g_pinchTarget == target);

		if (target == TARGET_BLOCK_PUNCH)
		{
			bool highlight = g_bDragging || g_bPinching;
			uint8_t br = highlight ? 255 : 0;
			uint8_t bg = highlight ? 230 : 0;
			uint8_t bb = 0;
			uint8_t ba = 255;
			DrawNativeCircle(centerX, centerY, radius + 3.5f, br, bg, bb, ba, 48);
			DrawNativeCircle(centerX, centerY, radius, 12, 12, 12, 225, 48);

			RwTexture* pTex = nullptr;
			if (pUI && pUI->blockPunchButton())
			{
				pTex = pUI->blockPunchButton()->getNormalTexture();
			}

			if (pTex)
			{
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
				RGBA textColor(255, 255, 255, 255);
				CFont::SetColor(&textColor);
				CFont::SetScale(ScaleX(0.72f * GetScaleFor(target)), ScaleY(0.95f * GetScaleFor(target)));
				CFont::SetJustify(0);
				CFont::SetOrientation(0);
				CFont::SetFontStyle(1);
				CFont::SetEdge(1);
				CFont::PrintString(centerX, centerY - ScaleY(10.0f * GetScaleFor(target)), "DEF");
			}

			if (highlight)
			{
				char szScaleText[48];
				snprintf(szScaleText, sizeof(szScaleText), "DEF: %.0f%% (Ketuk 2x / Pinch)", GetScaleFor(target) * 100.0f);
				RGBA hintColor(255, 235, 60, 255);
				CFont::SetColor(&hintColor);
				CFont::SetScale(ScaleX(0.48f), ScaleY(0.65f));
				CFont::SetJustify(0);
				CFont::SetOrientation(0);
				CFont::SetFontStyle(1);
				CFont::SetEdge(1);
				CFont::PrintString(centerX, pos.y + size.y + ScaleY(6.0f), szScaleText);
			}

			float toggleR = size.x * 0.28f;
			float toggleCY = pos.y + size.y + ScaleY(52.0f) + toggleR;
			bool on = g_bBlockPunchEnabled;
			uint8_t pr = on ? 40 : 60, pg = on ? 167 : 60, pb = on ? 69 : 60, pa = 235;
			DrawNativeCircle(centerX, toggleCY, toggleR + 3.0f, 0, 0, 0, 255, 32);
			DrawNativeCircle(centerX, toggleCY, toggleR, pr, pg, pb, pa, 32);

			RGBA labelColor(255, 255, 255, 255);
			CFont::SetColor(&labelColor);
			CFont::SetScale(ScaleX(0.42f), ScaleY(0.58f));
			CFont::SetJustify(0);
			CFont::SetOrientation(0);
			CFont::SetFontStyle(1);
			CFont::SetEdge(1);
			CFont::PrintString(centerX, toggleCY - ScaleY(14.0f), on ? "ON" : "OFF");
		}
		else
		{
			uint8_t br = isHighlight ? 255 : 0;
			uint8_t bg = isHighlight ? 230 : 0;
			DrawNativeCircle(centerX, centerY, radius + 3.5f, br, bg, 0, 255, 48);
			DrawNativeCircle(centerX, centerY, radius, 12, 12, 12, 225, 48);

			const char* label = (target == TARGET_VOICE) ? "MIC" : "G";
			RGBA textColor(255, 255, 255, 255);
			CFont::SetColor(&textColor);
			CFont::SetScale(ScaleX(0.52f * GetScaleFor(target)), ScaleY(0.74f * GetScaleFor(target)));
			CFont::SetJustify(0);
			CFont::SetOrientation(0);
			CFont::SetFontStyle(1);
			CFont::SetEdge(1);
			CFont::PrintString(centerX, centerY - ScaleY(10.0f * GetScaleFor(target)), label);

			if (isHighlight)
			{
				char szScaleText[64];
				snprintf(szScaleText, sizeof(szScaleText), "%s: %.0f%% (Ketuk 2x / Pinch)", TargetName(target), GetScaleFor(target) * 100.0f);
				RGBA hintColor(255, 235, 60, 255);
				CFont::SetColor(&hintColor);
				CFont::SetScale(ScaleX(0.44f), ScaleY(0.60f));
				CFont::SetJustify(0);
				CFont::SetOrientation(0);
				CFont::SetFontStyle(1);
				CFont::SetEdge(1);
				CFont::PrintString(centerX, pos.y + size.y + ScaleY(4.0f), szScaleText);
			}
		}
	}
}
