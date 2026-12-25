#pragma once
/* @exrn:id-exeren-core */

#include <imgui.h>
#include <cstdint>

class AdjustableHUDHook {
public:
	static void install();
	static bool isActive();
	static bool isOnFootTab();
	static bool onTouchEvent(int type, int num, int posX, int posY);

	static ImVec2 getBlockPunchPos();
	static void setBlockPunchPos(const ImVec2& pos);
	static ImVec2 getBlockPunchSize();
	static float getBlockPunchScale();
	static void setBlockPunchScale(float scale);
	static bool getBlockPunchEnabled();
	static void setBlockPunchEnabled(bool enabled);

	static ImVec2 getVoicePos();
	static ImVec2 getVoiceSize();
	static ImVec2 getPassengerPos();
	static ImVec2 getPassengerSize();

	static void loadSettings();
	static void saveSettings();
	static void restoreDefaults();

	static void onDraw();
};
