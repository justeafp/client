#pragma once
/* @exrn:id-exeren-core */

/**
 * ProtocolSession: sumber tunggal kebenaran mode protokol (DL vs 0.3.7).
 *
 * Latch di-set SEBELUM handshake dari settings.json (protocol_dl) dan tetap
 * konstan selama koneksi. Tidak berubah mid-connection.
 *
 * Settings::protocolDl() masih ada untuk compat baca settings.json saat init,
 * tapi semua konsumen runtime harus memakai ProtocolSession::isDl().
 */
class ProtocolSession {
public:
	static void initialize();
	static bool isDl() { return s_dl; }
	static void setDl(bool dl) { s_dl = dl; s_latched = true; }
	static bool isLatched() { return s_latched; }
	static void reset();

private:
	static bool s_dl;
	static bool s_latched;
};
