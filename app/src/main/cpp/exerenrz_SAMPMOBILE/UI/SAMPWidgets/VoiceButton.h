#pragma once
/* @exrn:id-exeren-core */

#include "../../Game/Game.h"
#include "../../Game/Util.h"

#include "../../Settings.h"

class VoiceButton : public Button {
public:
	VoiceButton()
			: Button("VOICE", UISettings::fontSize() / 2)
	{
		m_recording = false;
		m_texture_micro_on = LoadTextureFromTxd("samp", "voiceactive");
		m_texture_micro_off = LoadTextureFromTxd("samp", "voicepassive");
	}

	/* Tombol hanya benar-benar aktif saat voice chat diaktifkan di settings.
	   Tanpa override ini, draw() return early (tak menggambar) tapi visible()
	   tetap true -> Hooks menelan sentuhan pada area tombol yang tak terlihat. */
	virtual bool visible() override
	{
		return Settings::voice() && Button::visible();
	}

	virtual void draw(ImGuiRenderer* renderer) override
	{
		if (!visible()) {
			return;
		}

		if (m_texture_micro_on && m_texture_micro_off) {
			renderer->drawImage(absolutePosition(), absolutePosition() + size(), recording() ? m_texture_micro_on->raster : m_texture_micro_off->raster);
		}
		else {
			// Modern circular HUD fallback for Voice Button
			ImColor bgColor = recording() ? ImColor(220, 50, 50, 210) : ImColor(20, 20, 20, 195);
			ImColor borderColor = recording() ? ImColor(255, 120, 120, 255) : ImColor(0, 0, 0, 255);

			float radius = size().x * 0.5f;
			ImVec2 center = absolutePosition() + ImVec2(radius, radius);

			renderer->drawCircle(center, radius + 2.0f, borderColor, false, 3.0f);
			renderer->drawCircle(center, radius, bgColor, true);

			float fSize = UISettings::fontSize() * 0.55f;
			ImVec2 tSize = renderer->calculateTextSize("MIC", fSize);
			ImVec2 tPos = absolutePosition() + (size() - tSize) * 0.5f;
			renderer->drawText(tPos, ImColor(255, 255, 255, 255), "MIC", true, fSize);
		}
	}

	void touchPopEvent() override
	{
		setRecording(false);
	}

	void touchPushEvent() override
	{
		setRecording(true);
	}

	void setRecording(bool recording)
	{
		m_recording = recording;
		this->setCaptionColor(m_recording ? ImColor(1.0f, 0.0f, 0.0f) : ImColor(1.0f, 1.0f, 1.0f));
	}

	[[nodiscard]] bool recording() const { return m_recording; }
	RwTexture* activeTexture() const { return m_texture_micro_on; }
	RwTexture* passiveTexture() const { return m_texture_micro_off; }

private:
	bool m_recording;
	RwTexture* m_texture_micro_on;
	RwTexture* m_texture_micro_off;
};
