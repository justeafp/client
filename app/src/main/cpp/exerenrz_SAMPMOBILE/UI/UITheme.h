#pragma once
/* @exrn:id-exeren-core */

#include <imgui.h>

namespace UITheme {
	/* Aksen biru laut (palet ExSAMP). */
	static const ImColor Accent = ImColor(0x2F, 0x8F, 0xB5);
	static const ImColor AccentSoft = ImColor(0x2F, 0x8F, 0xB5, 180);
	static const ImColor PanelBg = ImColor(0.13f, 0.13f, 0.13f, 0.78f);
	/* Panel scoreboard: #0E1418 dengan alpha 0.92. */
	static const ImColor ScoreboardPanel = ImColor(0x0E, 0x14, 0x18, 235);
	/* Latar redup di belakang panel (maksimum). */
	static const float DimMaxAlpha = 0.35f;
	static const ImColor HeaderBg = ImColor(0.10f, 0.10f, 0.10f, 0.85f);
	static const ImColor Border = ImColor(0.75f, 0.75f, 0.75f, 0.6f);
	static const ImColor Text = ImColor(1.0f, 1.0f, 1.0f, 1.0f);
	static const ImColor TextDim = ImColor(0.70f, 0.70f, 0.70f, 1.0f);
	static const ImColor PingGood = ImColor(0.25f, 0.90f, 0.35f, 1.0f);
	static const ImColor PingMid = ImColor(0.95f, 0.80f, 0.20f, 1.0f);
	static const ImColor PingBad = ImColor(0.95f, 0.30f, 0.30f, 1.0f);
	static const ImColor LocalMark = ImColor(0x2F, 0x8F, 0xB5);

	/* Flag "kurangi animasi" (accessibility). Default off; bisa di-toggle dari UI. */
	static bool reduceMotion = false;

	void setReduceMotion(bool enabled);
	bool isReduceMotion();
}
