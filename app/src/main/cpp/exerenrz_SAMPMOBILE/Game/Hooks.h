#pragma once
/* @exrn:id-exeren-core */

class Hooks {
public:
	static void install();
	static void installPadHooks();
	static void installWidgetFixHooks();
	static void installCrosshairFixHooks();
};
