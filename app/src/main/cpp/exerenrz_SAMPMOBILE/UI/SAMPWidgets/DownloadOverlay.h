#pragma once
/* @exrn:id-exeren-core */

class DownloadOverlay : public Widget {
public:
	DownloadOverlay();

	virtual void draw(ImGuiRenderer* renderer) override;
	virtual bool contains(const ImVec2& pos) const override;
	virtual void touchPushEvent() override;
	virtual void touchMoveEvent(const ImVec2& delta) override;
	virtual void touchPopEvent() override;

private:
	bool hasContent() const;
	float headerHeight() const;
	float tabWidth() const;

	bool m_hidden;
	bool m_dragged;
};
