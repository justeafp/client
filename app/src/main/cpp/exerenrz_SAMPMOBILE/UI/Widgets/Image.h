#pragma once
/* @exrn:id-exeren-core */

class Image : public Widget {
public:
	Image(const std::string& arch_name, const std::string& name);

	virtual void performLayout() override;
	virtual void draw(ImGuiRenderer* renderer) override;

	RwTexture* texture() const { return m_texture; }

private:
	RwTexture* m_texture;
};