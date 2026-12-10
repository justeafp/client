#pragma once
/* @exrn:id-exeren-core */

class Patches {
public:
	static void preApply();
	static void apply();

	static void allocPlayers();
	static void initBetterPoolsSize();
};
