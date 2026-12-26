#pragma once
/* @exrn:id-exeren-core */

namespace sa { struct CPed; }

/* BlockPunchController
 *
 * Single source of truth untuk tombol "Block Punch" (tombol DEFF / nahan pukulan).
 *
 * Mekanika GTA SA PC: block aktif saat RMB (aim) + LSHIFT (jump) DITEKAN BERSAMAAN
 * -> CPad::GetBlock(). Di mobile kita simulasikan dengan meng-set
 * KEY_HANDBRAKE + KEY_JUMP pada LocalPlayerKeys.
 *
 * Kenapa controller ini dibutuhkan (perbaikan stabilitas dibanding implementasi lama):
 *   1. Hysteresis       : sekali engage, block TETAP aktif sampai jari dilepas walau
 *                         canBlock() sempat false sesaat (ganti senjata / animasi).
 *   2. Aim-first engage : HANDBRAKE (aim) di-set DULU, JUMP menyusul beberapa frame.
 *                         Mencegah "jump leak" (pemain melompat, bukan memblok).
 *   3. Re-arm delay     : setelah lepas, block tidak bisa engage lagi selama beberapa
 *                         frame -> mencegah jump tak sengaja saat spam ketuk.
 *   4. Suppression      : saat tidak memungkinkan untuk block, JUMP ditahan agar
 *                         melepas jari tidak memicu lompatan tak diinginkan.
 *   5. Atomic release   : kedua key dilepas bersamaan, tidak pernah tertinggal.
 */

class BlockPunchController
{
public:
	BlockPunchController();

	/* Dipanggil saat jari menekan tombol block. */
	void RequestBlock();
	/* Dipanggil saat jari melepas tombol block. */
	void ReleaseBlock();
	/* Dipaksa lepas (mis. player mati / masuk kendaraan / dialog terbuka). */
	void ForceRelease();
	/* Reset penuh saat aplikasi pause / kehilangan fokus (onPause / onWindowFocusChanged). */
	void OnAppPause();

	/* Dipanggil setiap frame dengan ped lokal dari hook. Mengelola state key & hysteresis. */
	void Update(sa::CPed* pPed);

	/* Apakah block sedang aktif (key sudah/akan dipasang). */
	bool IsEngaged() const { return m_bEngaged; }
	/* Apakah jari sedang menahan tombol. */
	bool IsHeld() const { return m_bHeld; }
	/* Apakah kondisi game memungkinkan untuk block (senjata melee, on foot, dll). */
	bool CanBlock() const;
	/* Kondisi yang memaksa block langsung berhenti (mati, masuk mobil, UI terbuka, input off). */
	bool IsBlockForbidden() const;
	/* Toggle tombol block on/off (dipakai HUD setting GTA). */
	static void SetEnabled(bool enabled) { m_bEnabled = enabled; }
	static bool IsEnabled() { return m_bEnabled; }

private:
	bool CanBlock(const sa::CPed* pPed) const;
	bool IsBlockForbidden(const sa::CPed* pPed) const;
	void ApplyKeys(bool jump);
	void ClearKeys();
	/* Self-healing: lepas semua override/klaim bila tombol tidak aktif terlalu lama. */
	void CheckInvariant();
	void ResetAll(const char* reason);

	bool m_bHeld;
	bool m_bEngaged;
	bool m_bWasPossible;
	bool m_bSuppressJump;
	bool m_bWasInVehicle;
	bool m_bWasDead;
	bool m_bWasNonMelee;
	int m_iEngageDelay;
	int m_iReArmDelay;
	int m_iGraceFrames;
	int m_iStaleFrames;

	static bool m_bEnabled;
};

/* Global singleton (didefinisikan di BlockPunchController.cpp) */
extern BlockPunchController g_blockPunch;
