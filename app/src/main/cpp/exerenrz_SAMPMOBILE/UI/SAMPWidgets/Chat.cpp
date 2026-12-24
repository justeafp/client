/* @exrn:id-exeren-core */
#include "../UI.h"
#include "../../Game/Game.h"
#include "../../Net/NetGame.h"
#include "../../Java/Java.h"
#include "../../Settings.h"
#include "../Loc.h"
#include <algorithm>

extern UI* pUI;
extern Game* pGame;
extern NetGame* pNetGame;

bool Chat::m_timestamp = false;

Chat::Chat()
		: ListBox(), m_commands(), m_editMode(false), m_lastTouchPos(0.0f, 0.0f), m_isDragging(false), m_activeButtonIdx(-1)
{
	m_timestamp = Settings::timestamp();
}

void Chat::setEditMode(bool enable)
{
	m_editMode = enable;
	m_isDragging = false;
	m_activeButtonIdx = -1;
}

void Chat::addChatMessage(const std::string& message, const std::string& nick, const ImColor& nick_color)
{
	std::string full_message = nick + "{FFFFFF}: " + message;
	addMessage(full_message, UI::fixcolor(nick_color));
}

void Chat::addInfoMessage(const std::string& format, ...)
{
	char tmp_buf[512];

	va_list args;
	va_start(args, format);
	vsprintf(tmp_buf, format.c_str(), args);
	va_end(args);

	addMessage(std::string(tmp_buf), ImColor(0x88, 0xFF, 0x62));
}

void Chat::addDebugMessage(const std::string& format, ...)
{
	char tmp_buf[512];

	va_list args;
	va_start(args, format);
	vsprintf(tmp_buf, format.c_str(), args);
	va_end(args);

	addMessage(std::string(tmp_buf), ImColor(0xA9, 0xC4, 0xE4));
}

void Chat::addClientMessage(const std::string& message, const ImColor& color)
{
	addMessage(message, UI::fixcolor(color));
}

void Chat::addMessage(const std::string& message, const ImColor& color)
{
	if (this->itemsCount() > UISettings::chatMaxMessages()) {
		this->removeItem(0);
	}

	auto item = new MessageItem(message, color);
	this->addItem(item);
	this->setScrollY(1.0f);
}

void Chat::addClientCommand(const std::string& cmd_name, const std::function<void(const std::string&)>& callback)
{
	m_commands[cmd_name] = callback;
}

bool Chat::contains(const ImVec2& pos) const
{
	if (m_editMode) {
		float headerH = pUI ? pUI->ScaleY(28.0f) : 28.0f;
		float toolbarH = pUI ? pUI->ScaleY(44.0f) : 44.0f;
		float toolbarW = ImMax(width(), pUI ? pUI->ScaleX(380.0f) : 380.0f);
		float totalW = ImMax(width(), toolbarW);
		ImVec2 minPos = ImVec2(absolutePosition().x - (pUI ? pUI->ScaleX(15.0f) : 15.0f), absolutePosition().y - headerH - (pUI ? pUI->ScaleY(8.0f) : 8.0f));
		ImVec2 maxPos = ImVec2(absolutePosition().x + totalW + (pUI ? pUI->ScaleX(15.0f) : 15.0f), absolutePosition().y + height() + toolbarH + (pUI ? pUI->ScaleY(12.0f) : 12.0f));
		return (pos.x >= minPos.x && pos.y >= minPos.y && pos.x <= maxPos.x && pos.y <= maxPos.y);
	}
	float padX = pUI ? pUI->ScaleX(20.0f) : 20.0f;
	float padY = pUI ? pUI->ScaleY(15.0f) : 15.0f;
	float minX = (absolutePosition().x < (pUI ? pUI->ScaleX(150.0f) : 150.0f)) ? 0.0f : (absolutePosition().x - padX);
	float minY = (absolutePosition().y < (pUI ? pUI->ScaleY(50.0f) : 50.0f)) ? 0.0f : (absolutePosition().y - padY);
	float maxX = absolutePosition().x + width() + padX;
	float maxY = absolutePosition().y + height() + padY;
	return (pos.x >= minX && pos.y >= minY && pos.x <= maxX && pos.y <= maxY);
}

void Chat::touchPushEvent()
{
	m_lastTouchPos = pushAbsolutePos();
	if (m_editMode) {
		ImVec2 pos = m_lastTouchPos;
		ImVec2 chatPos = absolutePosition();
		ImVec2 chatSz = size();
		float toolbarH = pUI ? pUI->ScaleY(44.0f) : 44.0f;
		float spacingY = pUI ? pUI->ScaleY(4.0f) : 4.0f;
		float toolbarW = ImMax(chatSz.x, pUI ? pUI->ScaleX(380.0f) : 380.0f);
		ImVec2 toolbarMin = ImVec2(chatPos.x, chatPos.y + chatSz.y + spacingY);
		ImVec2 toolbarMax = ImVec2(chatPos.x + toolbarW, toolbarMin.y + toolbarH);

		if (pos.x >= toolbarMin.x && pos.x <= toolbarMax.x &&
			pos.y >= toolbarMin.y && pos.y <= toolbarMax.y) {
			m_isDragging = false;
			float btnSpacing = pUI ? pUI->ScaleX(4.0f) : 4.0f;
			float btnW = (toolbarW - (btnSpacing * 7.0f)) / 6.0f;
			m_activeButtonIdx = -1;
			for (int i = 0; i < 6; i++) {
				float btnX = toolbarMin.x + btnSpacing + (float)i * (btnW + btnSpacing);
				if (pos.x >= btnX && pos.x <= btnX + btnW) {
					m_activeButtonIdx = i;
					break;
				}
			}
			return;
		}

		m_isDragging = true;
		m_activeButtonIdx = -1;
	}
}

void Chat::touchMoveEvent(const ImVec2& delta)
{
	if (m_editMode) {
		if (m_isDragging) {
			ImVec2 newPos = position() + delta;
			ImVec2 dispSize = ImGui::GetIO().DisplaySize;
			float headerH = pUI ? pUI->ScaleY(28.0f) : 28.0f;
			float toolbarH = pUI ? pUI->ScaleY(44.0f) : 44.0f;

			// Limit to screen edges
			if (newPos.x < 5.0f) newPos.x = 5.0f;
			if (newPos.y < headerH + 5.0f) newPos.y = headerH + 5.0f;
			if (newPos.x + width() > dispSize.x - 5.0f) newPos.x = dispSize.x - width() - 5.0f;
			if (newPos.y + height() + toolbarH > dispSize.y - 5.0f) newPos.y = dispSize.y - height() - toolbarH - 5.0f;

			setPosition(newPos);
			UISettings::m_chatPos = newPos;

			ImVec2 scale = UISettings::scaleFactor();
			if (scale.x > 0.0f && scale.y > 0.0f) {
				Settings::setChatPos(newPos / scale);
			} else {
				Settings::setChatPos(newPos);
			}
		}
		return;
	}

	ScrollPanel::touchMoveEvent(delta);
}

void Chat::touchPopEvent()
{
	if (m_editMode) {
		if (!m_isDragging && m_activeButtonIdx >= 0) {
			int btn = m_activeButtonIdx;
			m_activeButtonIdx = -1;

			if (btn == 0) { // - Baris
				int lines = Settings::chatstrings() - 1;
				if (lines < 3) lines = 3;
				Settings::setChatStrings(lines);
				UISettings::updateChatMetrics(ImGui::GetIO().DisplaySize);
				setFixedSize(UISettings::chatSize());
				setItemSize(UISettings::chatItemSize());
				performLayout();
			} else if (btn == 1) { // + Baris
				int lines = Settings::chatstrings() + 1;
				if (lines > 20) lines = 20;
				Settings::setChatStrings(lines);
				UISettings::updateChatMetrics(ImGui::GetIO().DisplaySize);
				setFixedSize(UISettings::chatSize());
				setItemSize(UISettings::chatItemSize());
				performLayout();
			} else if (btn == 2) { // - Lebar
				float newW = Settings::chatsize().x - 20.0f;
				if (newW < 80.0f) newW = 80.0f;
				Settings::setChatSize(ImVec2(newW, Settings::chatsize().y));
				UISettings::updateChatMetrics(ImGui::GetIO().DisplaySize);
				setFixedSize(UISettings::chatSize());
				setItemSize(UISettings::chatItemSize());
				performLayout();
			} else if (btn == 3) { // + Lebar
				float newW = Settings::chatsize().x + 20.0f;
				if (newW > 650.0f) newW = 650.0f;
				Settings::setChatSize(ImVec2(newW, Settings::chatsize().y));
				UISettings::updateChatMetrics(ImGui::GetIO().DisplaySize);
				setFixedSize(UISettings::chatSize());
				setItemSize(UISettings::chatItemSize());
				performLayout();
			} else if (btn == 4) { // SIMPAN
				setEditMode(false);
				Settings::save();
			} else if (btn == 5) { // RESET
				Settings::setChatPos(ImVec2(100.0f, 10.0f));
				Settings::setChatSize(ImVec2(400.0f, 130.0f));
				Settings::setChatStrings(9);
				UISettings::updateChatMetrics(ImGui::GetIO().DisplaySize);
				setPosition(UISettings::chatPos());
				setFixedSize(UISettings::chatSize());
				setItemSize(UISettings::chatItemSize());
				performLayout();
				Settings::save();
			}
			return;
		}

		m_isDragging = false;
		m_activeButtonIdx = -1;
		return;
	}

	if (pUI->scoreboard()->visible()) return;
	pUI->keyboard()->show(this);
}

void Chat::draw(ImGuiRenderer* renderer)
{
	if (m_editMode) {
		float headerH = pUI ? pUI->ScaleY(28.0f) : 28.0f;
		float toolbarH = pUI ? pUI->ScaleY(44.0f) : 44.0f;
		float spacingY = pUI ? pUI->ScaleY(4.0f) : 4.0f;
		ImVec2 chatPos = absolutePosition();
		ImVec2 chatSz = size();

		// 1. Chat box background and border
		renderer->drawRect(chatPos, chatPos + chatSz, ImColor(15, 20, 30, 210), true);
		renderer->drawRect(chatPos, chatPos + chatSz, ImColor(255, 215, 0, 240), false, 2.0f);

		// 2. Top Header Bar (Drag Handle)
		float headerW = ImMax(chatSz.x, pUI ? pUI->ScaleX(160.0f) : 160.0f);
		ImVec2 headerMin = ImVec2(chatPos.x, chatPos.y - headerH);
		ImVec2 headerMax = ImVec2(chatPos.x + headerW, chatPos.y);
		renderer->drawRect(headerMin, headerMax, ImColor(30, 38, 55, 240), true);
		renderer->drawRect(headerMin, headerMax, ImColor(255, 215, 0, 255), false, 1.5f);

		std::string headerTitle = "✥ GESER CHAT ✥";
		ImVec2 titleSz = renderer->calculateTextSize(headerTitle, UISettings::fontSize() * 0.40f);
		ImVec2 titlePos = ImVec2(headerMin.x + (headerW - titleSz.x) / 2.0f, headerMin.y + (headerH - titleSz.y) / 2.0f);
		renderer->drawText(titlePos, ImColor(255, 235, 120), headerTitle, true, UISettings::fontSize() * 0.40f);

		// 3. Bottom Toolbar
		float toolbarW = ImMax(chatSz.x, pUI ? pUI->ScaleX(380.0f) : 380.0f);
		ImVec2 toolbarMin = ImVec2(chatPos.x, chatPos.y + chatSz.y + spacingY);
		ImVec2 toolbarMax = ImVec2(chatPos.x + toolbarW, toolbarMin.y + toolbarH);
		renderer->drawRect(toolbarMin, toolbarMax, ImColor(20, 25, 38, 240), true);
		renderer->drawRect(toolbarMin, toolbarMax, ImColor(80, 140, 220, 240), false, 1.5f);

		// 4. Buttons in Toolbar
		float btnSpacing = pUI ? pUI->ScaleX(4.0f) : 4.0f;
		float btnW = (toolbarW - (btnSpacing * 7.0f)) / 6.0f;
		float btnH = toolbarH - (pUI ? pUI->ScaleY(6.0f) : 6.0f);
		float btnY = toolbarMin.y + (pUI ? pUI->ScaleY(3.0f) : 3.0f);

		struct TButton {
			const char* label;
			ImColor bg;
			ImColor border;
			ImColor text;
		};

		TButton btns[6] = {
			{"- Baris", ImColor(45, 55, 75),  ImColor(90, 110, 150), ImColor(240, 240, 240)},
			{"+ Baris", ImColor(45, 55, 75),  ImColor(90, 110, 150), ImColor(240, 240, 240)},
			{"- Lebar", ImColor(45, 55, 75),  ImColor(90, 110, 150), ImColor(240, 240, 240)},
			{"+ Lebar", ImColor(45, 55, 75),  ImColor(90, 110, 150), ImColor(240, 240, 240)},
			{Loc::Get("chat.save"),  ImColor(35, 130, 60), ImColor(55, 190, 85),  ImColor(255, 255, 255)},
			{Loc::Get("chat.reset"), ImColor(140, 40, 40), ImColor(200, 60, 60),  ImColor(255, 255, 255)}
		};

		for (int i = 0; i < 6; i++) {
			float btnX = toolbarMin.x + btnSpacing + (float)i * (btnW + btnSpacing);
			ImVec2 bMin = ImVec2(btnX, btnY);
			ImVec2 bMax = ImVec2(btnX + btnW, btnY + btnH);

			ImColor btnBg = (m_activeButtonIdx == i) ? ImColor(70, 130, 230) : btns[i].bg;
			renderer->drawRect(bMin, bMax, btnBg, true);
			renderer->drawRect(bMin, bMax, btns[i].border, false, 1.0f);

			ImVec2 lSz = renderer->calculateTextSize(btns[i].label, UISettings::fontSize() * 0.36f);
			ImVec2 lPos = ImVec2(bMin.x + (btnW - lSz.x) / 2.0f, bMin.y + (btnH - lSz.y) / 2.0f);
			renderer->drawText(lPos, btns[i].text, btns[i].label, true, UISettings::fontSize() * 0.36f);
		}
	}

	ListBox::draw(renderer);
}

void Chat::activateEvent(bool active)
{
	/*if (active) {
		this->setScrollable(true);
	}
	else {
		this->setScrollable(false);
	}*/
}

void Chat::keyboardEvent(const std::string& input)
{
	if (input.empty()) return;

	if (input[0] == '/') {
		std::string cmd_name;
		std::string cmd_param;

		size_t space_pos = input.find(' ');
		if (space_pos != std::string::npos) {
			cmd_name = input.substr(1, space_pos - 1);
			cmd_param = input.substr(space_pos + 1);
		}
		else {
			cmd_name = input.substr(1);
		}

		auto cmd = m_commands.find(cmd_name);
		if (cmd != m_commands.end()) {
			cmd->second(cmd_param);
		}
		else {
			if (pNetGame) {
				pNetGame->SendChatCommand(input.c_str());
			}
		}
	}
	else {
		if (pNetGame) {
			pNetGame->SendChatMessage(input.c_str());
		}
	}
}
