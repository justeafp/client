// samp_cef.inc – Pawn Include untuk sistem SA-MP CEF Mobile (ExSAMP)
// Mendukung DUA MODE:
//   1. Mode Pure Pawn (TANPA RakNet / TANPA plugin tambahan) -> Kompatibel 100% dengan SAMPVOICE, Nex-AC, & Pterodactyl.
//   2. Mode RakNet (Jika server memakai pawn.raknet) -> Menggunakan custom packet ID 250.
//
// ============================================================
// Cara Penggunaan:
//   #include <a_samp>
//   // Jika ingin pakai RakNet, taruh #include <pawn.raknet> SEBELUM samp_cef
//   #include <samp_cef>
//
//   public OnPlayerSpawn(playerid) {
//       CEF_ShowBrowser(playerid, "cef/hud.html", "{\"health\":100,\"money\":5000}");
//       return 1;
//   }
//
//   public OnCEFEvent(playerid, const eventName[], const data[]) {
//       printf("[CEF] Player %d kirim event: %s -> %s", playerid, eventName, data);
//       return 1;
//   }
// ============================================================

#if defined _samp_cef_included
    #endinput
#endif
#define _samp_cef_included

#define CEF_DIALOG_ID           (32766)
#define CEF_PACKET_ID           (250)

#define CEF_CMD_SHOW_BROWSER    (0x01)
#define CEF_CMD_SHOW_HTML       (0x02)
#define CEF_CMD_HIDE_BROWSER    (0x03)
#define CEF_CMD_EXECUTE_JS      (0x04)
#define CEF_CMD_UPDATE_DATA     (0x05)
#define CEF_CMD_TRIGGER_EVENT   (0x06)

forward OnCEFEvent(playerid, const eventName[], const data[]);

#if defined _Pawn_RakNet_included_ || defined CEF_USE_RAKNET

// ============================================================
// [MODE 1: RAKNET] Memakai Pawn.RakNet jika tersedia di server
// ============================================================

static stock CEF_WriteString(BitStream:bs, const str[], maxlen = sizeof(str)) {
    new len = strlen(str);
    if (len > maxlen) len = maxlen;
    BS_WriteUINT16(bs, len);
    BS_WriteString(bs, str, len);
}

stock CEF_ShowBrowser(playerid, const assetPath[], const jsonData[] = "{}") {
    new BitStream:bs = BS_New();
    BS_WriteUINT8(bs, CEF_PACKET_ID);
    BS_WriteUINT8(bs, CEF_CMD_SHOW_BROWSER);
    CEF_WriteString(bs, assetPath);
    CEF_WriteString(bs, jsonData);
    BS_Send(bs, playerid, 1, 1);
    BS_Delete(bs);
}

stock CEF_ShowHTML(playerid, const html[], const jsonData[] = "{}") {
    new BitStream:bs = BS_New();
    BS_WriteUINT8(bs, CEF_PACKET_ID);
    BS_WriteUINT8(bs, CEF_CMD_SHOW_HTML);
    CEF_WriteString(bs, html, 64000);
    CEF_WriteString(bs, jsonData);
    BS_Send(bs, playerid, 1, 1);
    BS_Delete(bs);
}

stock CEF_HideBrowser(playerid) {
    new BitStream:bs = BS_New();
    BS_WriteUINT8(bs, CEF_PACKET_ID);
    BS_WriteUINT8(bs, CEF_CMD_HIDE_BROWSER);
    BS_Send(bs, playerid, 1, 1);
    BS_Delete(bs);
}

stock CEF_ExecuteJS(playerid, const jsCode[]) {
    new BitStream:bs = BS_New();
    BS_WriteUINT8(bs, CEF_PACKET_ID);
    BS_WriteUINT8(bs, CEF_CMD_EXECUTE_JS);
    CEF_WriteString(bs, jsCode, 16000);
    BS_Send(bs, playerid, 1, 1);
    BS_Delete(bs);
}

stock CEF_UpdateData(playerid, const jsonData[]) {
    new BitStream:bs = BS_New();
    BS_WriteUINT8(bs, CEF_PACKET_ID);
    BS_WriteUINT8(bs, CEF_CMD_UPDATE_DATA);
    CEF_WriteString(bs, jsonData);
    BS_Send(bs, playerid, 1, 1);
    BS_Delete(bs);
}

stock CEF_SetInteractive(playerid, bool:interactive) {
    new BitStream:bs = BS_New();
    BS_WriteUINT8(bs, CEF_PACKET_ID);
    BS_WriteUINT8(bs, 0x07); // CEF_CMD_SET_INTERACTIVE
    BS_WriteUINT8(bs, interactive ? 1 : 0);
    BS_Send(bs, playerid, 1, 1);
    BS_Delete(bs);
}

#else

// ============================================================
// [MODE 2: PURE PAWN / TANPA RAKNET]
// Menggunakan ShowPlayerDialog (ID 32766) yang dicegat langsung oleh klien.
// 100% Native SA-MP, TANPA plugin tambahan, aman untuk SAMPVOICE & Nex-AC!
// ============================================================

stock CEF_ShowBrowser(playerid, const assetPath[], const jsonData[] = "{}") {
    new buffer[2048];
    format(buffer, sizeof(buffer), "SHOW:%s:%s", assetPath, jsonData);
    ShowPlayerDialog(playerid, CEF_DIALOG_ID, DIALOG_STYLE_MSGBOX, "$CEF$", buffer, "OK", "");
}

stock CEF_ShowHTML(playerid, const html[], const jsonData[] = "{}") {
    new buffer[4096];
    format(buffer, sizeof(buffer), "HTML:%s:%s", html, jsonData);
    ShowPlayerDialog(playerid, CEF_DIALOG_ID, DIALOG_STYLE_MSGBOX, "$CEF$", buffer, "OK", "");
}

stock CEF_HideBrowser(playerid) {
    ShowPlayerDialog(playerid, CEF_DIALOG_ID, DIALOG_STYLE_MSGBOX, "$CEF$", "HIDE", "OK", "");
}

stock CEF_ExecuteJS(playerid, const jsCode[]) {
    new buffer[2048];
    format(buffer, sizeof(buffer), "JS:%s", jsCode);
    ShowPlayerDialog(playerid, CEF_DIALOG_ID, DIALOG_STYLE_MSGBOX, "$CEF$", buffer, "OK", "");
}

stock CEF_UpdateData(playerid, const jsonData[]) {
    new buffer[2048];
    format(buffer, sizeof(buffer), "UPD:%s", jsonData);
    ShowPlayerDialog(playerid, CEF_DIALOG_ID, DIALOG_STYLE_MSGBOX, "$CEF$", buffer, "OK", "");
}

stock CEF_SetInteractive(playerid, bool:interactive) {
    new buffer[32];
    format(buffer, sizeof(buffer), "INTERACTIVE:%d", interactive ? 1 : 0);
    ShowPlayerDialog(playerid, CEF_DIALOG_ID, DIALOG_STYLE_MSGBOX, "$CEF$", buffer, "OK", "");
}

// Hook OnDialogResponse bawaan SA-MP untuk menangkap event dari browser
public OnDialogResponse(playerid, dialogid, response, listitem, inputtext[]) {
    if (dialogid == CEF_DIALOG_ID) {
        // Format inputtext: "eventName|eventData"
        new pos = -1;
        for (new i = 0; inputtext[i] != '\0'; i++) {
            if (inputtext[i] == '|') {
                pos = i;
                break;
            }
        }
        if (pos != -1) {
            new evName[64], evData[1024];
            strmid(evName, inputtext, 0, pos, sizeof(evName));
            strmid(evData, inputtext, pos + 1, strlen(inputtext), sizeof(evData));
            CallLocalFunction("OnCEFEvent", "dss", playerid, evName, evData);
        } else {
            CallLocalFunction("OnCEFEvent", "dss", playerid, inputtext, "{}");
        }
        return 1; // Konsumsi dialog, jangan diteruskan ke gamemode/Nex-AC
    }
    #if defined CEF_OnDialogResponse
        return CEF_OnDialogResponse(playerid, dialogid, response, listitem, inputtext);
    #else
        return 0;
    #endif
}

#if defined _ALS_OnDialogResponse
    #undef OnDialogResponse
#else
    #define _ALS_OnDialogResponse
#endif
#define OnDialogResponse CEF_OnDialogResponse
#if defined CEF_OnDialogResponse
    forward CEF_OnDialogResponse(playerid, dialogid, response, listitem, inputtext[]);
#endif

#endif

// ============================================================
// Broadcast helpers (berlaku untuk kedua mode)
// ============================================================

stock CEF_ShowBrowserAll(const assetPath[], const jsonData[] = "{}") {
    for (new i = 0; i < MAX_PLAYERS; i++) {
        if (IsPlayerConnected(i)) CEF_ShowBrowser(i, assetPath, jsonData);
    }
}

stock CEF_HideBrowserAll() {
    for (new i = 0; i < MAX_PLAYERS; i++) {
        if (IsPlayerConnected(i)) CEF_HideBrowser(i);
    }
}

stock CEF_UpdateDataAll(const jsonData[]) {
    for (new i = 0; i < MAX_PLAYERS; i++) {
        if (IsPlayerConnected(i)) CEF_UpdateData(i, jsonData);
    }
}
