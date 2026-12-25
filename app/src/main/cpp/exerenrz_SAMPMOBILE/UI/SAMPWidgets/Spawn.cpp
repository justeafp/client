/* @exrn:id-exeren-core */
#include "../UI.h"
#include "../../Game/Game.h"
#include "../../Net/NetGame.h"
#include "../Loc.h"

extern NetGame* pNetGame;

Spawn::Spawn()
		: Layout(Orientation::HORIZONTAL)
{
	m_buttonPrev = new Button("<<", UISettings::fontSize() / 2);
	m_buttonSpawn = new Button(Loc::Get("spawn.button"), UISettings::fontSize() / 2);
	m_buttonNext = new Button(">>", UISettings::fontSize() / 2);

	m_buttonPrev->setCallback([]() { if (pNetGame) pNetGame->SendPrevClass(); });
	m_buttonSpawn->setCallback([]() { if (pNetGame) pNetGame->SendSpawn(); });
	m_buttonNext->setCallback([]() { if (pNetGame) pNetGame->SendNextClass(); });

	this->addChild(m_buttonPrev);
	this->addChild(m_buttonSpawn);
	this->addChild(m_buttonNext);
}