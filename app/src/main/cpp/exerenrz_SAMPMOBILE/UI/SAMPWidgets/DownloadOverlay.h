#pragma once
/* @exrn:id-exeren-core */

class DownloadOverlay : public Widget {
public:
	DownloadOverlay();

	virtual void draw(ImGuiRenderer* renderer) override;
};
