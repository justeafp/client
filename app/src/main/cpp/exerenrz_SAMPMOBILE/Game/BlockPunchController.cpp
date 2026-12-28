/* @exrn:id-exeren-core */
#include "BlockPunchController.h"
#include "Game.h"
#include "Pad.h"
#include "../UI/UI.h"
#include "../Net/NetGame.h"

extern UI* pUI;
extern Game* pGame;
extern NetGame* pNetGame;

/* Block punch dinonaktifkan sementara; akan dikerjakan ulang oleh tim lain. */
bool BlockPunchController::m_bEnabled = false;

/* Tuning (dalam frame @60fps) */
static const int BLOCK_ENGAGE_DELAY = 2;   /* HANDBRAKE dulu 2 frame sebelum JUMP -> anti jump-leak */
static const int BLOCK_REARM_DELAY  = 5;   /* jeda setelah lepas sebelum bisa engage lagi -> anti double-jump */
static const int BLOCK_GRACE_FRAMES = 15;  /* toleransi flicker ~250ms sebelum block dipaksa lepas */

static uint8_t GetPedWeaponType(const sa::CPed* pPed)
{
	if (!pPed || pPed->m_nActiveWeaponSlot >= sa::NUM_WEAPON_SLOTS)
		return 0;
	return static_cast<uint8_t>(pPed->m_aWeapons[pPed->m_nActiveWeaponSlot].dwType);
}

BlockPunchController g_blockPunch;

BlockPunchController::BlockPunchController()
{
	m_bHeld = false;
	m_bEngaged = false;
	m_bWasPossible = false;
	m_bSuppressJump = false;
	m_iEngageDelay = 0;
	m_iReArmDelay = 0;
	m_iGraceFrames = 0;
	m_iStaleFrames = 0;
	m_bWasInVehicle = false;
	m_bWasDead = false;
	m_bWasNonMelee = false;
}

void BlockPunchController::ResetAll(const char* reason)
{
	/* Lepas semua key yang pernah dipasang + state klaim. Dipakai saat field
	 * (senjata/kendaraan/mati/pause) berubah agar tidak ada key tertinggal. */
	m_bHeld = false;
	m_bEngaged = false;
	m_bSuppressJump = false;
	m_iEngageDelay = 0;
	m_iGraceFrames = 0;
	m_iReArmDelay = 0;
	m_iStaleFrames = 0;
	ClearKeys();
	spdlog::info("BlockPunch: reset all ({})", reason ? reason : "invariant");
}

void BlockPunchController::CheckInvariant()
{
	/* Tombol tidak ditekan tetapi masih ada override/klaim aktif > 10 frame.
	 * Ini menutup kasus touch-up yang terlewat (ACTION_CANCEL / pointer hilang). */
	bool keysLeaked = !m_bHeld && (m_bEngaged || m_bSuppressJump
			|| LocalPlayerKeys.bKeys[ePadKeys::KEY_HANDBRAKE]);
	if (keysLeaked) {
		m_iStaleFrames++;
		if (m_iStaleFrames > 10) {
			spdlog::warn("BlockPunch: override tertinggal {} frame, reset paksa", m_iStaleFrames);
			ResetAll("stale-override");
		}
	} else {
		m_iStaleFrames = 0;
	}
}

void BlockPunchController::ApplyKeys(bool jump)
{
	LocalPlayerKeys.bKeys[ePadKeys::KEY_HANDBRAKE] = true;
	LocalPlayerKeys.bKeys[ePadKeys::KEY_JUMP] = jump;
}

void BlockPunchController::ClearKeys()
{
	LocalPlayerKeys.bKeys[ePadKeys::KEY_HANDBRAKE] = false;
	LocalPlayerKeys.bKeys[ePadKeys::KEY_JUMP] = false;
}

bool BlockPunchController::CanBlock() const
{
	return CanBlock(GamePool_FindPlayerPed());
}

bool BlockPunchController::CanBlock(const sa::CPed* pPed) const
{
	if (!pNetGame || !pGame)
		return false;

	/* Sembunyikan saat mode TextDraw selection aktif (konsisten tombol native GTA SA) */
	if (pNetGame->GetTextDrawPool() && pNetGame->GetTextDrawPool()->GetState())
		return false;

	/* Sembunyikan saat Dialog / Keyboard / Scoreboard terbuka */
	if (pUI && (pUI->dialog()->visible() || pUI->keyboard()->visible() || pUI->scoreboard()->visible()))
		return false;

	/* Sembunyikan saat game input dimatikan */
	if (!pGame->IsGameInputEnabled())
		return false;

	if (!pPed || pPed->m_fHealth <= 0.0f || pPed->IsInVehicle() || pPed->IsAPassenger())
		return false;

	/* Hanya izinkan block saat memegang senjata melee / tangan kosong (weapon 0..15) */
	if (GetPedWeaponType(pPed) > 15)
		return false;

	return true;
}

bool BlockPunchController::IsBlockForbidden() const
{
	return IsBlockForbidden(GamePool_FindPlayerPed());
}

bool BlockPunchController::IsBlockForbidden(const sa::CPed* pPed) const
{
	/* Kondisi "hard fail": block harus langsung berhenti, tanpa grace window.
	 * Daftar ini sengaja TIDAK termasuk perubahan senjata (soft fail) supaya
	 * block tidak drop saat animasi ganti senjata sedang berjalan. */
	if (!pNetGame || !pGame)
		return true;

	if (!m_bEnabled)
		return true;

	if (pUI && (pUI->dialog()->visible() || pUI->keyboard()->visible() || pUI->scoreboard()->visible()))
		return true;

	if (pNetGame->GetTextDrawPool() && pNetGame->GetTextDrawPool()->GetState())
		return true;

	if (!pGame->IsGameInputEnabled())
		return true;

	if (!pPed || pPed->m_fHealth <= 0.0f || pPed->IsInVehicle() || pPed->IsAPassenger())
		return true;

	return false;
}

void BlockPunchController::RequestBlock()
{
	m_bHeld = true;
}

void BlockPunchController::ReleaseBlock()
{
	m_bHeld = false;
}

void BlockPunchController::ForceRelease()
{
	m_bHeld = false;
	if (m_bEngaged)
	{
		m_bEngaged = false;
		m_iEngageDelay = 0;
		ClearKeys();
	}
	m_bSuppressJump = false;
	m_iGraceFrames = 0;
	m_iReArmDelay = BLOCK_REARM_DELAY;
}

void BlockPunchController::OnAppPause()
{
	ResetAll("app-pause");
}

void BlockPunchController::Update(sa::CPed* pPed)
{
	CheckInvariant();
	bool possible = CanBlock(pPed);

	/* Reset penuh saat konteks berubah: masuk/keluar kendaraan, mati, ganti senjata
	 * ke non-melee, atau input dimatikan. Sebelumnya hanya IsBlockForbidden yang dicek,
	 * sehingga state klaim/key bisa tertinggal. */
	bool inVehicleNow = pPed != nullptr && (pPed->IsInVehicle() || pPed->IsAPassenger());
	bool vehicleChanged = (pPed != nullptr) && (inVehicleNow != m_bWasInVehicle);
	bool deadNow = (pPed == nullptr) || pPed->m_fHealth <= 0.0f;
	bool weaponNow = pPed != nullptr && GetPedWeaponType(pPed) > 15;
	if (vehicleChanged || (deadNow && !m_bWasDead) || (weaponNow && !m_bWasNonMelee)) {
		ResetAll(vehicleChanged ? "vehicle" : (deadNow ? "dead" : "weapon"));
	}
	if (pPed != nullptr) {
		m_bWasInVehicle = inVehicleNow;
	}
	m_bWasDead = deadNow;
	m_bWasNonMelee = weaponNow;

	/* Kondisi hard-fail (mati / masuk mobil / UI terbuka / input off / tombol mati)
	 * langsung lepas tanpa grace window. */
	if (IsBlockForbidden(pPed))
	{
		if (m_bEngaged || m_bHeld || m_bSuppressJump)
			ForceRelease();
		m_bWasPossible = false;
		return;
	}

	/* Re-arm delay: setelah lepas, tunggu beberapa frame sebelum boleh engage lagi */
	if (m_iReArmDelay > 0)
		m_iReArmDelay--;

	/* ---- Transisi engage: jari menahan + kondisi valid + cooldown habis ---- */
	if (m_bHeld && possible && !m_bEngaged && m_iReArmDelay == 0)
	{
		m_bEngaged = true;
		m_iEngageDelay = BLOCK_ENGAGE_DELAY;
		m_iGraceFrames = BLOCK_GRACE_FRAMES;
		/* HANDBRAKE (aim) dulu, JUMP menyusul setelah delay -> cegah jump-leak */
		ApplyKeys(false);
	}

	/* ---- Hysteresis: block tetap aktif walau canBlock() flicker sesaat ---- */
	if (m_bEngaged)
	{
		if (possible)
		{
			m_iGraceFrames = BLOCK_GRACE_FRAMES;
		}
		else if (m_iGraceFrames > 0)
		{
			/* Soft-fail (mis. animasi ganti senjata): beri grace window */
			m_iGraceFrames--;
		}

		if (m_iGraceFrames == 0 || !m_bHeld)
		{
			/* Lepas: soft-fail terlalu lama, atau jari dilepas */
			m_bEngaged = false;
			m_iEngageDelay = 0;
			ClearKeys();
			m_iReArmDelay = BLOCK_REARM_DELAY;
		}
		else
		{
			if (m_iEngageDelay > 0)
				m_iEngageDelay--;
			/* HANDBRAKE + JUMP bersamaan; JUMP menyusul setelah engage-delay */
			ApplyKeys(m_iEngageDelay == 0);
		}
	}

	/* ---- Suppression: jari masih menahan tapi block tidak aktif -> tahan JUMP ---- */
	m_bSuppressJump = (m_bHeld && !m_bEngaged);
	if (m_bSuppressJump)
	{
		LocalPlayerKeys.bKeys[ePadKeys::KEY_JUMP] = false;
	}

	m_bWasPossible = possible;
}
