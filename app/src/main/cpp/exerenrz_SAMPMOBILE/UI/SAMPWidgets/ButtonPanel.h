#pragma once
/* @exrn:id-exeren-core */

class ButtonPanel : public Layout {
public:
	ButtonPanel();

	bool extended() { return m_extended; }

	void minimize();
	void maximize();

private:
	bool m_extended;

	Button* m_extend;
	Button* m_esc;
	Button* m_tab;
	Button* m_alt;
	Button* m_spc;
	Button* m_f;
	Button* m_h;
	Button* m_2;
	Button* m_y;
	Button* m_n;
	Button* m_c;
	//Button* m_g;

public:
	class PassengerButton : public Image {
	public:
		PassengerButton();

		bool visible() override;
		void draw(ImGuiRenderer* renderer) override;
		void touchPopEvent() override;
	};

	class BlockPunchButton : public Image {
	public:
		BlockPunchButton();

		bool visible() override;
		void draw(ImGuiRenderer* renderer) override;
		void touchPushEvent() override;
		void touchPopEvent() override;

		/* Tombol sedang ditahan jari (state dari BlockPunchController) */
		bool isPressed() const;
		RwTexture* getNormalTexture() const { return m_textureNormal; }
		void resetBlockState();

	private:
		bool canBlock();

		RwTexture* m_textureNormal;
		RwTexture* m_textureHover;
	};
};
