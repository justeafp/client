#pragma once
/* @exrn:id-exeren-core */

#include <vector>
#include <string>

#include "../UITheme.h"

class Scoreboard : public Widget
{

public:
	Scoreboard();
	virtual void draw(ImGuiRenderer* renderer) override;
	void processUpdating();

	virtual bool visible() override;
	virtual void setVisible(bool visible) override;
	bool isOpen() const { return m_open; }

	virtual void touchPushEvent() override;
	virtual void touchMoveEvent(const ImVec2& delta) override;
	virtual void touchPopEvent() override;

private:
	struct PlayerRow {
		uint32_t dwID;
		std::string name;
		int iScore;
		int32_t dwPing;
		uint32_t dwColor;
		int iState;
		bool local;
	};

	enum SortKey { SORT_NONE, SORT_ID, SORT_NAME, SORT_SCORE, SORT_PING };

	void updateAnimation();
	void applySort();
	void toggleSort(SortKey key);

	std::vector<PlayerRow> m_rows;
	int m_offset;
	bool m_sorted;
	uint32_t m_tickProcessingUpdate;
	int m_hoveredItem;
	int m_selectedItem;
	bool m_wasVisible;

	// Pilihan baris (berdasarkan ID pemain)
	bool m_hasSelection;
	uint32_t m_selectedPlayerId;

	// animasi
	bool m_open;
	float m_anim;
	float m_animBegin;
	uint32_t m_animStart;
	bool m_animReduce;

	// sort
	SortKey m_sortKey;
	bool m_sortAsc;

	// touch + layout
	ImVec2 m_touchStart;
	ImVec2 m_touchLast;
	bool m_touchDragging;
	float m_touchDragThreshold;
	float m_bodyTop;
	float m_rowHeight;
	float m_rowPitch;
	ImVec2 m_childMin;
	ImVec2 m_childMax;

	// header sort (geometry)
	float m_headerTop;
	float m_headerHeight;
	float m_headerX[5];
};


