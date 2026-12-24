/* @exrn:id-exeren-core */
#include <algorithm>
#include <cmath>
#include "../UI.h"
#include "../Loc.h"
#include "../../Client.h"
#include "../../Game/Game.h"
#include "../../Net/NetGame.h"

extern UI* pUI;
extern Game* pGame;
extern NetGame* pNetGame;

/* Perbandingan nama case-insensitive (NDK tidak punya _stricmp). */
static int ciCompare(const std::string& a, const std::string& b)
{
	size_t n = a.size() < b.size() ? a.size() : b.size();
	for (size_t i = 0; i < n; i++) {
		unsigned char ca = (unsigned char)a[i];
		unsigned char cb = (unsigned char)b[i];
		if (ca >= 'A' && ca <= 'Z') ca = (unsigned char)(ca - 'A' + 'a');
		if (cb >= 'A' && cb <= 'Z') cb = (unsigned char)(cb - 'A' + 'a');
		if (ca != cb) return ca < cb ? -1 : 1;
	}
	if (a.size() == b.size()) return 0;
	return a.size() < b.size() ? -1 : 1;
}

Scoreboard::Scoreboard()
	: m_offset(0), m_sorted(false), m_tickProcessingUpdate(0),
	  m_hoveredItem(-1), m_selectedItem(-1), m_wasVisible(false),
	  m_hasSelection(false), m_selectedPlayerId(0),
	  m_open(false), m_anim(0.0f), m_animBegin(0.0f), m_animStart(0), m_animReduce(false),
	  m_sortKey(SORT_NONE), m_sortAsc(false),
	  m_touchStart(ImVec2(0.0f, 0.0f)), m_touchLast(ImVec2(0.0f, 0.0f)),
	  m_touchDragging(false), m_bodyTop(0.0f), m_rowHeight(0.0f), m_rowPitch(0.0f),
	  m_childMin(ImVec2(0.0f, 0.0f)), m_childMax(ImVec2(0.0f, 0.0f)),
	  m_headerTop(0.0f), m_headerHeight(0.0f)
{
	float scale = 1.0f;
	if (UISettings::scaleFactor().y > 0.0f) scale = UISettings::scaleFactor().y;
	m_touchDragThreshold = 10.0f * scale;
	for (int i = 0; i < 5; i++) m_headerX[i] = 0.0f;
}

/* Animasi buka 200ms ease-out cubic, tutup 140ms. Bisa diinterupsi:
 * setiap perubahan target hanya me-restart timer dari nilai m_anim saat ini.
 * Tanpa overshoot/bounce. */
void Scoreboard::updateAnimation()
{
	if (m_animReduce || UITheme::reduceMotion) {
		m_anim = m_open ? 1.0f : 0.0f;
		return;
	}

	uint32_t now = GetTickCount();
	float duration = m_open ? 200.0f : 140.0f;
	float t = (float)(now - m_animStart) / duration;
	if (t >= 1.0f) {
		m_anim = m_open ? 1.0f : 0.0f;
		return;
	}
	if (t < 0.0f) t = 0.0f;

	if (m_open) {
		float inv = 1.0f - t;
		float ease = 1.0f - inv * inv * inv; // ease-out cubic
		m_anim = m_animBegin + (1.0f - m_animBegin) * ease;
	}
	else {
		m_anim = m_animBegin * (1.0f - t);
	}
}

void Scoreboard::setVisible(bool visible)
{
	if (visible == m_open) {
		Widget::setVisible(visible);
		return;
	}
	updateAnimation();          /* ambil nilai animasi terkini (interupsi halus) */
	m_animBegin = m_anim;
	m_animStart = GetTickCount();
	m_open = visible;
	Widget::setVisible(visible);
}

bool Scoreboard::visible()
{
	/* Tetap true selama animasi tutup berjalan agar panel masih tergambar. */
	if (m_open) return true;
	if (m_anim > 0.0f) return true;
	return false;
}

void Scoreboard::toggleSort(SortKey key)
{
	if (m_sortKey == key) {
		m_sortAsc = !m_sortAsc;
	}
	else {
		m_sortKey = key;
		m_sortAsc = false; // default: menurun untuk angka
	}
	m_sorted = (m_sortKey != SORT_NONE);
	applySort();
}

void Scoreboard::applySort()
{
	if (m_sortKey == SORT_NONE) return;

	std::stable_sort(m_rows.begin(), m_rows.end(), [this](const PlayerRow& a, const PlayerRow& b) {
		bool less;
		switch (m_sortKey) {
			case SORT_ID: less = a.dwID < b.dwID; break;
			case SORT_NAME: less = ciCompare(a.name, b.name) < 0; break;
			case SORT_SCORE: less = a.iScore < b.iScore; break;
			case SORT_PING: less = a.dwPing < b.dwPing; break;
			default: less = false; break;
		}
		return m_sortAsc ? less : !less;
	});
}

void Scoreboard::touchPushEvent()
{
	Widget::touchPushEvent();
	m_touchStart = ImGui::GetIO().MousePos;
	m_touchLast = m_touchStart;
	m_touchDragging = false;
}

void Scoreboard::touchMoveEvent(const ImVec2& delta)
{
	Widget::touchMoveEvent(delta);
	m_touchLast = ImGui::GetIO().MousePos;
	ImVec2 d = m_touchLast - m_touchStart;
	if (fabsf(d.x) >= m_touchDragThreshold || fabsf(d.y) >= m_touchDragThreshold) {
		m_touchDragging = true;
	}
}

void Scoreboard::touchPopEvent()
{
	Widget::touchPopEvent();
	if (!visible()) return;
	if (m_touchDragging) {
		/* Geser = scroll, bukan tap: jangan pilih baris. */
		m_touchDragging = false;
		return;
	}
	if (m_rows.empty() || m_rowHeight <= 0.0f) return;

	ImVec2 pos = m_touchLast;

	/* Tap pada header kolom = sort. */
	if (pos.y >= m_headerTop && pos.y <= m_headerTop + m_headerHeight) {
		for (int c = 0; c < 4; c++) {
			if (pos.x >= m_headerX[c] && pos.x < m_headerX[c + 1]) {
				SortKey keys[4] = { SORT_ID, SORT_NAME, SORT_SCORE, SORT_PING };
				toggleSort(keys[c]);
				break;
			}
		}
		return;
	}

	/* Hanya area daftar (child window) yang bisa memilih baris. */
	if (pos.x < m_childMin.x || pos.x > m_childMax.x) return;
	if (pos.y < m_childMin.y || pos.y > m_childMax.y) return;

	int idx = m_offset + (int)floorf((pos.y - m_bodyTop) / (m_rowPitch > 0.0f ? m_rowPitch : m_rowHeight));
	if (idx < m_offset || idx >= (int)m_rows.size()) return;

	m_hoveredItem = idx;

	/* Tap pertama = pilih baris (highlight). Tap kedua pada baris yang sama =
	 * kirim RPC_ClickPlayer lalu tutup, sesuai perilaku asli. */
	if (m_hasSelection && m_selectedPlayerId == m_rows[idx].dwID) {
		RakNet::BitStream bsSend;
		bsSend.Write(m_rows[idx].dwID);
		bsSend.Write(0); // 0 from scoreboard
		if (pNetGame) pNetGame->GetRakClient()->RPC(&RPC_ClickPlayer, &bsSend, HIGH_PRIORITY, RELIABLE_ORDERED, 0, false, UNASSIGNED_NETWORK_ID, nullptr);
		m_hasSelection = false;
		m_selectedPlayerId = 0;
		setVisible(false);
	}
	else {
		m_hasSelection = true;
		m_selectedPlayerId = m_rows[idx].dwID;
	}
	m_selectedItem = idx;
}

void scrollWhenDragging(bool x, bool y)
{
	ImGuiIO& io = ImGui::GetIO();
	ImVec2 windowPos = ImGui::GetWindowPos();
	ImVec2 windowSize = ImGui::GetWindowSize();

	if (io.MousePos.x >= windowPos.x && io.MousePos.x <= windowPos.x + windowSize.x &&
			io.MousePos.y >= windowPos.y && io.MousePos.y <= windowPos.y + windowSize.y) {
		ImVec2 mouse_delta = io.MouseDelta;
		if (x && mouse_delta.x != 0.0f && fabsf(mouse_delta.x) <= 100.0f) ImGui::SetScrollX(ImGui::GetScrollX() + -mouse_delta.x);
		if (y && mouse_delta.y != 0.0f && fabsf(mouse_delta.y) <= 100.0f) ImGui::SetScrollY(ImGui::GetScrollY() + -mouse_delta.y);
	}
}

void Scoreboard::draw(ImGuiRenderer* renderer)
{
	updateAnimation();

	if (!visible()) {
		m_wasVisible = false;
		/* Panel ditutup: buang pilihan supaya buka berikutnya mulai bersih. */
		m_hasSelection = false;
		m_selectedPlayerId = 0;
		m_selectedItem = -1;
		return;
	}

	/* Saat panel dibuka, paksa refresh seketika (reset tick) supaya baris
	 * langsung terisi dan tap pertama tidak hilang. */
	if (!m_wasVisible && m_open) {
		m_wasVisible = true;
		m_tickProcessingUpdate = 0;
		m_hasSelection = false;
		m_selectedPlayerId = 0;
		m_selectedItem = -1;
		m_hoveredItem = -1;
	}
	processUpdating();

	/* Panel lebar 58% layar, tinggi 60% layar - terpusat. */
	{
		const ImVec2& disp = ImGui::GetIO().DisplaySize;
		float panelW = disp.x * 0.58f;
		float panelH = disp.y * 0.60f;
		if (panelW > disp.x) panelW = disp.x;
		if (panelH > disp.y) panelH = disp.y;
		setSize(ImVec2(panelW, panelH));
		setPosition(ImVec2((disp.x - panelW) * 0.5f, (disp.y - panelH) * 0.5f));
	}

	char szPlayerCount[30];
	sprintf(szPlayerCount, Loc::Get("score.players"), (int)m_rows.size());

	float uiScale = UISettings::scaleFactor().y > 0.0f ? UISettings::scaleFactor().y : 1.0f;

	ImGui::PushStyleColor(ImGuiCol_WindowBg, ImVec4(
			UITheme::ScoreboardPanel.Value.x, UITheme::ScoreboardPanel.Value.y,
			UITheme::ScoreboardPanel.Value.z, UITheme::ScoreboardPanel.Value.w * m_anim));
	ImGui::PushStyleColor(ImGuiCol_Border, ImVec4(0.75f, 0.75f, 0.75f, 1.0f));
	ImGui::PushStyleColor(ImGuiCol_ChildBg, ImVec4(0.0f, 0.0f, 0.0f, 0.80f));
	ImGui::PushStyleVar(ImGuiStyleVar_Alpha, m_anim);

	ImGui::Begin("Scoreboard", nullptr,
			ImGuiWindowFlags_NoTitleBar | ImGuiWindowFlags_NoResize | ImGuiWindowFlags_NoSavedSettings | ImGuiWindowFlags_NoDecoration | ImGuiWindowFlags_NoMove | ImGuiWindowFlags_NoScrollbar | ImGuiWindowFlags_NoScrollWithMouse);

	/* Latar redup di belakang panel: 0 -> 0.35 mengikuti animasi. */
	ImGui::GetBackgroundDrawList()->AddRectFilled(
			ImVec2(0.0f, 0.0f), ImGui::GetIO().DisplaySize,
			ImColor(0.0f, 0.0f, 0.0f, UITheme::DimMaxAlpha * m_anim));

	ImGui::Columns(2, "ScoreboardInfo", false);
	if (pNetGame) ImGui::Text("%s", Encoding::cp2utf(pNetGame->m_hostName).c_str());
	ImGui::SetColumnWidth(-1, size().x - (ImGui::CalcTextSize(szPlayerCount).x + (ImGui::GetStyle().ItemSpacing.x * 2)));
	ImGui::NextColumn();
	ImGui::Text("%s", szPlayerCount);
	ImGui::SetColumnWidth(-1, ImGui::CalcTextSize(szPlayerCount).x + ImGui::GetStyle().ItemSpacing.x);
	ImGui::Columns();

	ImGui::SetCursorPosY(ImGui::GetCursorPosY() + 5);

	/* Header kolom: bisa di-tap untuk sort (^ = asc, v = desc). */
	{
		ImGuiWindow* win = ImGui::GetCurrentWindow();
		float x0 = win->Pos.x + win->WindowPadding.x;
		float usable = size().x - win->WindowPadding.x * 2.0f;
		float frac[4] = { 0.10f, 0.45f, 0.20f, 0.25f };
		m_headerTop = ImGui::GetCursorScreenPos().y;
		m_headerHeight = ImGui::GetTextLineHeight();
		m_headerX[0] = x0;
		for (int c = 0; c < 4; c++) m_headerX[c + 1] = m_headerX[c] + usable * frac[c];

		const char* labels[4] = { Loc::Get("score.id"), Loc::Get("score.name"), Loc::Get("score.score"), Loc::Get("score.ping") };
		SortKey keys[4] = { SORT_ID, SORT_NAME, SORT_SCORE, SORT_PING };
		ImVec4 hdrCol(0.57f, 0.65f, 0.78f, 1.0f);
		ImVec4 hdrActive(UITheme::Accent.Value.x, UITheme::Accent.Value.y, UITheme::Accent.Value.z, 1.0f);

		ImGui::SetCursorScreenPos(ImVec2(m_headerX[0], m_headerTop));
		for (int c = 0; c < 4; c++) {
			bool active = (m_sortKey == keys[c]);
			const char* suffix = "";
			if (active) suffix = m_sortAsc ? " ^" : " v";
			std::string label = std::string(labels[c]) + suffix;
			ImGui::SetCursorScreenPos(ImVec2(m_headerX[c], m_headerTop));
			ImGui::TextColored(active ? hdrActive : hdrCol, "%s", label.c_str());
		}
		ImGui::SetCursorScreenPos(ImVec2(m_headerX[0], m_headerTop + m_headerHeight + 5.0f * uiScale));
	}

	ImGui::BeginChild("ScoreboardChild", ImVec2(-1, (size().y - (UISettings::fontSize() / 2) * 3) - ImGui::GetStyle().ItemSpacing.y), true,
			ImGuiWindowFlags_HorizontalScrollbar | ImGuiWindowFlags_AlwaysVerticalScrollbar | ImGuiWindowFlags_NoSavedSettings);
	m_childMin = ImGui::GetWindowPos();
	m_childMax = m_childMin + ImGui::GetWindowSize();


	if (m_rows.empty()) {
		/* Panel tetap digambar walau data belum siap, supaya tap pertama
		 * tidak hilang dan user melihat status yang jelas. */
		ImGui::TextColored(ImVec4(0.70f, 0.70f, 0.70f, 1.0f), "%s", Loc::Get("score.measuring"));
		m_bodyTop = ImGui::GetCursorScreenPos().y;
		m_rowHeight = 0.0f;
	}
	else {
		ImGui::Columns(4, "ScoreboardBody", false);
		m_bodyTop = ImGui::GetCursorScreenPos().y;
		m_rowHeight = (UISettings::fontSize() / 2) + ImGui::GetStyle().ItemSpacing.y;

		/* Pilihan disimpan per ID pemain: jika pemain itu hilang dari daftar,
		 * pilihan direset agar tap berikutnya tidak salah sasaran. */
		m_selectedItem = -1;
		if (m_hasSelection) {
			for (int i = 0; i < (int)m_rows.size(); i++) {
				if (m_rows[i].dwID == m_selectedPlayerId) {
					m_selectedItem = i;
					break;
				}
			}
			if (m_selectedItem < 0) {
				m_hasSelection = false;
				m_selectedPlayerId = 0;
			}
		}

		float barW = 4.0f * uiScale;
		ImColor selBg(UITheme::Accent.Value.x, UITheme::Accent.Value.y, UITheme::Accent.Value.z, 0.22f * m_anim);
		ImColor selBar(UITheme::Accent.Value.x, UITheme::Accent.Value.y, UITheme::Accent.Value.z, 1.0f * m_anim);

		int endplayer = (int)m_rows.size();
		float firstRowY = 0.0f;
		for (int line = m_offset; line < endplayer; line++) {
			ImVec2 rowMin = ImGui::GetCursorScreenPos();
			if (line == m_offset) firstRowY = rowMin.y;

			if (m_selectedItem == line) {
				ImGuiWindow* w = ImGui::GetCurrentWindow();
				float x0 = w->Pos.x + w->WindowPadding.x;
				float x1 = w->Pos.x + w->Size.x - w->WindowPadding.x - w->ScrollbarSizes.x;
				ImDrawList* dl = ImGui::GetWindowDrawList();
				dl->AddRectFilled(ImVec2(x0, rowMin.y), ImVec2(x1, rowMin.y + m_rowHeight), selBg);
				dl->AddRectFilled(ImVec2(x0, rowMin.y), ImVec2(x0 + barW, rowMin.y + m_rowHeight), selBar);
			}

			ImGui::PushID(line);

			std::string itemid = "##" + std::to_string(line);
			ImGui::Selectable(itemid.c_str(), false, ImGuiSelectableFlags_SpanAllColumns, ImVec2(0.0f, m_rowHeight));
			ImGui::SameLine();

			ImGui::PopID();

			char szPlayerId[30], szScore[30], szPing[30];
			sprintf(szPlayerId, "%d", m_rows[line].dwID);
			sprintf(szScore, "%d", m_rows[line].iScore);
			sprintf(szPing, "%d", m_rows[line].dwPing);

			ImColor nameCol = m_rows[line].local
				? ImColor(UITheme::LocalMark.Value.x, UITheme::LocalMark.Value.y, UITheme::LocalMark.Value.z, 1.0f)
				: UI::fixcolor(m_rows[line].dwColor);

			ImGui::TextColored(nameCol, "%s", szPlayerId);
			ImGui::SetColumnWidth(-1, size().x / 100 * 10);
			ImGui::NextColumn();

			if (m_rows[line].local) {
				ImGui::TextColored(nameCol, "%s (you)", m_rows[line].name.c_str());
			}
			else {
				ImGui::TextColored(nameCol, "%s", m_rows[line].name.c_str());
			}
			ImGui::SetColumnWidth(-1, size().x / 100 * 45);
			ImGui::NextColumn();

			ImGui::TextColored(UI::fixcolor(m_rows[line].dwColor), "%s", szScore);
			ImGui::SetColumnWidth(-1, size().x / 100 * 20);
			ImGui::NextColumn();

			int32_t ping = m_rows[line].dwPing;
			ImColor pingCol = (ping < 0 || ping > 250) ? UITheme::PingBad
				: (ping > 120 ? UITheme::PingMid : UITheme::PingGood);
			ImGui::TextColored(pingCol, "%s", szPing);
			ImGui::SetColumnWidth(-1, size().x / 100 * 25);
			ImGui::NextColumn();
		}
		ImGui::EndColumns();

		/* Pitch baris diukur nyata dari posisi kursor (Selectable + spacing). */
		m_rowPitch = (ImGui::GetCursorScreenPos().y - firstRowY) / (float)(endplayer - m_offset);
		if (m_rowPitch <= 0.0f) m_rowPitch = m_rowHeight;
	}

	scrollWhenDragging(false, true);

	ImGui::EndChild();

	ImGui::SetWindowSize(ImVec2(size().x, size().y));
	/* Geser naik 14dp saat muncul (alpha ditangani ImGuiStyleVar_Alpha). */
	float slide = (1.0f - m_anim) * 14.0f * uiScale;
	ImGui::SetWindowPos(ImVec2(position().x, position().y + slide));
	ImGui::End();

	ImGui::PopStyleVar(1);
	ImGui::PopStyleColor(3);
}

void Scoreboard::processUpdating()
{
	if (!pNetGame) return;

	if (m_tickProcessingUpdate != 0 && (GetTickCount() - m_tickProcessingUpdate) <= 2000) return;
	m_tickProcessingUpdate = GetTickCount();

	CPlayerPool* pPlayerPool = pNetGame->GetPlayerPool();
	if (!pPlayerPool) return;

	pNetGame->UpdatePlayerScoresAndPings();

	m_rows.clear();

	/* Pemain lokal selalu baris pertama. */
	CLocalPlayer* pLocal = pPlayerPool->GetLocalPlayer();
	if (pLocal) {
		PlayerRow row;
		row.dwID = pPlayerPool->GetLocalPlayerID();
		const char* szName = pPlayerPool->GetLocalPlayerName();
		row.name = szName ? szName : "";
		row.iScore = pPlayerPool->GetLocalPlayerScore();
		row.dwPing = pPlayerPool->GetLocalPlayerPing();
		row.dwColor = pLocal->GetPlayerColorAsRGBA();
		row.iState = 0; /* CLocalPlayer tidak menyimpan state seperti CRemotePlayer */
		row.local = true;
		m_rows.push_back(row);
	}

	PLAYERID localId = pPlayerPool->GetLocalPlayerID();
	for (PLAYERID x = 0; x < MAX_PLAYERS; x++) {
		/* Slot lokal dapat true (PlayerPool.cpp mem-set saat spawn), jadi
		 * wajib lewati ID lokal agar baris tidak duplikat. */
		if (x == localId) continue;
		if (!pPlayerPool->GetSlotState(x)) continue;

		CRemotePlayer* pPlayer = pPlayerPool->GetAt(x);
		if (!pPlayer) continue;
		if (pPlayer->IsNPC()) continue;

		PlayerRow row;
		row.dwID = x;
		const char* szName = pPlayerPool->GetPlayerName(x);
		row.name = szName ? szName : "";
		row.iScore = pPlayerPool->GetPlayerScore(x);
		row.dwPing = pPlayerPool->GetPlayerPing(x);
		row.dwColor = pPlayer->GetPlayerColor();
		row.iState = (int)pPlayer->GetState();
		row.local = false;
		m_rows.push_back(row);
	}

	if (m_sorted) {
		applySort();
	}

	if (m_selectedItem >= (int)m_rows.size()) m_selectedItem = -1;
	if (m_offset < 0) m_offset = 0;
}
