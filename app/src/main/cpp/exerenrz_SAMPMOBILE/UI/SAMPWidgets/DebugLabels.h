#pragma once
/* @exrn:id-exeren-core */

class DebugLabels : public Widget {
public:
	DebugLabels() = default;
	virtual void draw(ImGuiRenderer* renderer) override;
};
