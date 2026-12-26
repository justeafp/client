package ro.exerenrzsampmobile.launcher.utils;
/* @exrn:id-exeren-core */

import com.joom.paranoid.Obfuscate;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;
import java.util.StringTokenizer;

@Obfuscate
public class SampQuery {

    private DatagramSocket socket = null;
    private InetAddress serverip = null;
    private String serveraddress = "";
    private final int serverport;
    private final Random f = new Random();
    private boolean isValidAddr = true;
    private final String charset = "windows-1251";
    private final Random random = new Random();

    public SampQuery(String srvip, int srvport) {
        this.serverport = srvport;
        try {
            serverip = InetAddress.getByName(srvip);
            serveraddress = serverip.getHostAddress();
        } catch (UnknownHostException e) {
            this.isValidAddr = false;
            serveraddress = null;
        }

        try {
            socket = new DatagramSocket();
            socket.setSoTimeout(2000);
        } catch (SocketException e) {
            this.isValidAddr = false;
            serveraddress = null;
        }
    }

    public boolean isOnline() {
        if (isValidAddr && socket != null) {
            byte[] randomBytes = generateRandomBytes();
            byte[] data = null;

            try {
                String pktData = "p" + new String(randomBytes, charset);
                sendPacket(initPacket(pktData));
                data = receiveData();
            } catch (UnsupportedEncodingException e) {
                e.printStackTrace();
            }

            if (data != null && data.length >= 15 &&
                    data[10] == 112 && data[11] == randomBytes[0] &&
                    data[12] == randomBytes[1] && data[13] == randomBytes[2]) {
                return data[14] == randomBytes[3];
            }
        }
        return false;
    }

    private byte[] generateRandomBytes() {
        byte[] randomBytes = new byte[4];
        random.nextBytes(randomBytes);
        randomBytes[0] = (byte) (randomBytes[0] % 100 + 110);
        randomBytes[1] = (byte) (randomBytes[1] % 128);
        randomBytes[2] = (byte) (randomBytes[2] % 128);
        randomBytes[3] = (byte) (randomBytes[3] % 50);
        return randomBytes;
    }

    public String[] getInfo() {
        String[] infos = new String[6];
        if (!isValidAddr || socket == null) return null;
        try {
            sendPacket(initPacket("i"));
            byte[] raw = receiveData();
            if (raw == null) return null;
            ByteBuffer buff = ByteBuffer.wrap(raw);
            buff.order(ByteOrder.LITTLE_ENDIAN);
            buff.position(11);

            // Password
            infos[0] = String.valueOf(buff.get() == 1 ? 1 : 0);

            // Players
            infos[1] = String.valueOf(buff.getShort());

            // Max Players
            infos[2] = String.valueOf(buff.getShort());

            // Hostname
            int hostnamelength = buff.getInt();
            infos[3] = convert(buff, hostnamelength);

            // Gamemode
            int gamemodelength = buff.getInt();
            infos[4] = convert(buff, gamemodelength);

            // Language
            int languagelength = buff.getInt();
            infos[5] = convert(buff, languagelength);

            return infos;
        } catch (Exception e) {
            return null;
        }
    }

    private DatagramPacket initPacket(String type) {
        DatagramPacket pkt;
        try {
            String pktdata = "SAMP" + "zalupa" + type;

            byte[] IPS;
            IPS = pktdata.getBytes(charset);

            StringTokenizer IP = new StringTokenizer(serveraddress, ".");
            IPS[4] = (byte)Integer.parseInt(IP.nextToken());
            IPS[5] = (byte)Integer.parseInt(IP.nextToken());
            IPS[6] = (byte)Integer.parseInt(IP.nextToken());
            IPS[7] = (byte)Integer.parseInt(IP.nextToken());
            IPS[8] = (byte)(serverport & 255);
            IPS[9] = (byte)(serverport >> 8 & 255);
            pkt = new DatagramPacket(IPS, IPS.length, serverip, serverport);
        } catch (Exception e) {
            pkt = null;
            return pkt;
        }

        return pkt;
    }

    private byte[] receiveData() {
        DatagramSocket s = socket;
        if (s == null) return null;
        byte[] data = new byte[3072];
        DatagramPacket getpacket;
        try {
            getpacket = new DatagramPacket(data, 3072);
            s.receive(getpacket);
        } catch (IOException ignored) {
            // Timeout / tidak ada balasan -> null (bukan data kosong palsu)
            return null;
        } catch (NullPointerException ignored) {
            // Socket ditutup thread lain saat menunggu
            return null;
        }
        return getpacket.getData();
    }

    private void sendPacket(DatagramPacket d) {
        /* initPacket() bisa null (alamat tak valid) -> socket.send(null) melempar NPE. */
        if (d == null || socket == null) return;
        try {
            socket.send(d);
        } catch (IOException ignored) {
        } catch (NullPointerException ignored) {
            /* Socket bisa ditutup thread lain saat pause/disconnect. */
        }

    }

    public void close() {
        if (socket != null) {
            try {
                socket.close();
            } catch (Exception ignored) {
            }
            socket = null;
        }
    }

    public long e() {
        long var4;
        long var6;
        if (!isValidAddr || socket == null) return -1L;
        try {
            byte[] var1 = this.f();
            StringBuilder var2 = new StringBuilder();
            var2.append("p");
            String var3 = new String(var1, charset);
            var2.append(var3);
            var4 = System.currentTimeMillis();
            sendPacket(initPacket(var2.toString()));
            byte[] resp = receiveData();
            var6 = System.currentTimeMillis();
            // Validasi echo: huruf 'p' (112) pada offset 10 + 4 byte acak cocok.
            // Tanpa ini, timeout akan menghasilkan angka ping palsu.
            if (resp == null || resp.length < 15) return -1L;
            if (resp[10] != 112) return -1L;
            if (resp[11] != var1[0] || resp[12] != var1[1] ||
                    resp[13] != var1[2] || resp[14] != var1[3]) return -1L;
        } catch (UnsupportedEncodingException var8) {
            var8.printStackTrace();
            return -1L;
        }

        return var6 - var4;
    }

    /**
     * Opcode 'v' -> versi SA-MP server. return null jika tidak tersedia / timeout.
     */
    public String getVersion() {
        try {
            sendPacket(initPacket("v"));
            byte[] data = receiveData();
            if (data == null || data.length < 13) return null;
            ByteBuffer buff = ByteBuffer.wrap(data);
            buff.position(11);
            int len = buff.get() & 0xFF;
            if (len <= 0 || len > 32) return null;
            byte[] n = new byte[len];
            for (int i = 0; i < len; i++) n[i] = buff.get();
            return new String(n, charset);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Opcode 'c' -> daftar pemain (nama + skor). return null jika gagal.
     */
    public String[][] getPlayers() {
        try {
            sendPacket(initPacket("c"));
            byte[] data = receiveData();
            if (data == null || data.length < 13) return null;
            ByteBuffer buff = ByteBuffer.wrap(data);
            buff.order(ByteOrder.LITTLE_ENDIAN);
            buff.position(11);
            int count = buff.getShort() & 0xFFFF;
            if (count < 0 || count > 500) return null;
            String[][] players = new String[count][2];
            for (int i = 0; i < count; i++) {
                /* Paket bisa terpotong: hentikan dengan data yang valid saja. */
                if (buff.remaining() < 1) return players;
                int nameLen = buff.get() & 0xFF;
                if (buff.remaining() < nameLen + 4) return players;
                byte[] n = new byte[nameLen];
                buff.get(n);
                players[i][0] = new String(n, charset);
                players[i][1] = String.valueOf(buff.getInt());
            }
            return players;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Opcode 'r' -> daftar rules (key -> value). return null jika gagal.
     */
    public String[][] getRules() {
        try {
            sendPacket(initPacket("r"));
            byte[] data = receiveData();
            if (data == null || data.length < 13) return null;
            ByteBuffer buff = ByteBuffer.wrap(data);
            buff.order(ByteOrder.LITTLE_ENDIAN);
            buff.position(11);
            int count = buff.getShort() & 0xFFFF;
            if (count > 200) return null;
            String[][] rules = new String[count][2];
            for (int i = 0; i < count; i++) {
                if (buff.remaining() < 1) return null;
                int kLen = buff.get() & 0xFF;
                if (buff.remaining() < kLen) return null;
                byte[] k = new byte[kLen];
                buff.get(k);
                if (buff.remaining() < 1) return null;
                int vLen = buff.get() & 0xFF;
                if (buff.remaining() < vLen) return null;
                byte[] v = new byte[vLen];
                buff.get(v);
                rules[i][0] = new String(k, charset);
                rules[i][1] = new String(v, charset);
            }
            return rules;
        } catch (Exception e) {
            return null;
        }
    }

    byte[] f() {
        byte[] var1 = new byte[4];
        this.f.nextBytes(var1);
        var1[0] = (byte)(var1[0] % 100 + 110 & 255);
        var1[1] = (byte)(var1[1] % 128);
        var1[2] = (byte)(var1[2] % 128);
        var1[3] = (byte)(var1[3] % 50 & 255);
        return var1;
    }

    private String convert(ByteBuffer buff, int length) throws UnsupportedEncodingException {
        byte[] n = new byte[length];
        try{
            for (int x = 0; x < length; x++)
                n[x] = buff.get();
        }
        catch (Exception ignored) {
        }
        return new String(n,charset);
    }
}