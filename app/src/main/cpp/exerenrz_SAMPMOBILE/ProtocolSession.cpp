/* @exrn:id-exeren-core */
#include "ProtocolSession.h"
#include "Settings.h"
#include <spdlog/spdlog.h>

bool ProtocolSession::s_dl = false;
bool ProtocolSession::s_latched = false;

void ProtocolSession::initialize()
{
	s_dl = Settings::protocolDl();
	s_latched = true;
	spdlog::info("ProtocolSession latched: dl={}", s_dl);
}

void ProtocolSession::reset()
{
	s_dl = false;
	s_latched = false;
}
