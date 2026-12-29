package ro.exerenrzsampmobile.launcher.ui.fragment;
/* @exrn:id-exeren-core */

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.joom.paranoid.Obfuscate;

import java.util.ArrayList;
import java.util.List;

import ro.exerenrzsampmobile.launcher.R;
import ro.exerenrzsampmobile.launcher.utils.Utils;

@Obfuscate
public class SupportPageFragment extends Fragment {

    private RecyclerView recyclerView;
    private TutorialAdapter adapter;
    private final List<TutorialItem> fullList = new ArrayList<>();
    private String selectedCategory = "ALL";
    private String searchQuery = "";

    private LinearLayout faqChips;
    private TextView faqCount;
    private View faqSearchClear;

    private TextView tabAll, tabIc, tabVoice, tabJobs, tabMobilador, tabTroubleshoot;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_support_page, container, false);

        tabAll = view.findViewById(R.id.tab_all);
        tabIc = view.findViewById(R.id.tab_ic);
        tabVoice = view.findViewById(R.id.tab_voice);
        tabJobs = view.findViewById(R.id.tab_jobs);
        tabMobilador = view.findViewById(R.id.tab_mobilador);
        tabTroubleshoot = view.findViewById(R.id.tab_troubleshoot);

        recyclerView = view.findViewById(R.id.faqView);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        recyclerView.setHasFixedSize(false);

        initTutorialData();
        loadFaqFromAssets();

        adapter = new TutorialAdapter(new ArrayList<>(fullList), this::openUrl);
        recyclerView.setAdapter(adapter);

        faqChips = view.findViewById(R.id.faq_chips);
        faqCount = view.findViewById(R.id.faq_count);
        buildChips();
        setupSearch(view);

        // Footer Discord click
        View discordFooter = view.findViewById(R.id.discord_footer);
        if (discordFooter != null) {
            discordFooter.setOnClickListener(v -> openUrl(Utils.discord));
        }
        TextView discordText = view.findViewById(R.id.discordText);
        if (discordText != null) {
            discordText.setOnClickListener(v -> openUrl(Utils.discord));
        }

        applyFilters();
        return view;
    }

    private void setupSearch(View view) {
        EditText search = view.findViewById(R.id.faqsearch);
        faqSearchClear = view.findViewById(R.id.faq_search_clear);
        if (search != null) {
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
                @Override public void afterTextChanged(Editable s) {
                    searchQuery = s == null ? "" : s.toString().trim().toLowerCase();
                    if (faqSearchClear != null) {
                        faqSearchClear.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                    }
                    if (adapter != null) applyFilters();
                }
            });
        }
        if (faqSearchClear != null) {
            faqSearchClear.setOnClickListener(v -> {
                if (search != null) search.setText("");
            });
        }
    }

    private void buildChips() {
        if (faqChips == null) return;
        faqChips.removeAllViews();
        addChip("Semua", "ALL");
        // FAQ lebih dulu, lalu kategori panduan sesuai urutan kemunculan.
        addChip("FAQ", "FAQ");
        java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
        for (TutorialItem item : fullList) {
            if (!"FAQ".equals(item.categoryKey) && seen.add(item.categoryKey)) {
                addChip(item.categoryKey, item.categoryKey);
            }
        }
    }

    private void addChip(String label, String key) {
        TextView chip = new TextView(requireContext());
        float density = getResources().getDisplayMetrics().density;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(28 * density));
        lp.setMarginEnd(Math.round(5 * density));
        chip.setLayoutParams(lp);
        chip.setText(label);
        chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 8f);
        chip.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
        chip.setGravity(Gravity.CENTER);
        int pad = Math.round(11 * density);
        chip.setPadding(pad, 0, pad, 0);
        chip.setTag(key);
        chip.setOnClickListener(v -> setCategory(key));
        faqChips.addView(chip);
    }

    private void setCategory(String category) {
        selectedCategory = category;
        styleChips();
        applyFilters();
    }

    private void styleChips() {
        if (faqChips == null) return;
        for (int i = 0; i < faqChips.getChildCount(); i++) {
            View child = faqChips.getChildAt(i);
            if (!(child instanceof TextView)) continue;
            TextView chip = (TextView) child;
            boolean active = selectedCategory.equals(chip.getTag());
            chip.setBackgroundResource(active
                    ? R.drawable.bg_ui_chip_active : R.drawable.bg_ui_chip_inactive);
            chip.setTextColor(getResources().getColor(active
                    ? R.color.ui_accent : R.color.ui_text_2));
        }
    }

    private void applyFilters() {
        if (adapter == null) return;
        List<TutorialItem> filtered = new ArrayList<>();
        for (TutorialItem item : fullList) {
            if (!"ALL".equals(selectedCategory) && !selectedCategory.equals(item.categoryKey)) continue;
            if (!searchQuery.isEmpty()) {
                String hay = (item.title + " " + item.body + " " + item.categoryLabel).toLowerCase();
                if (!hay.contains(searchQuery)) continue;
            }
            filtered.add(item);
        }
        adapter.updateData(filtered);
        if (faqCount != null) faqCount.setText(filtered.size() + " panduan");
        styleChips();
    }

    private void loadFaqFromAssets() {
        try (java.io.InputStream is = requireContext().getAssets().open("faq-id.json")) {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            for (ro.exerenrzsampmobile.launcher.utils.FaqLoader.FaqItem item
                    : ro.exerenrzsampmobile.launcher.utils.FaqLoader.parse(bos.toString("UTF-8"))) {
                fullList.add(new TutorialItem(
                        "FAQ", "FAQ",
                        item.question, item.answer, "", ""));
            }
        } catch (Exception ignored) {
        }
    }

    private void initTutorialData() {
        fullList.clear();

        // 1. Tutorial IC via Bot Register Discord ExSAMP (Otomatis & Instan)
        fullList.add(new TutorialItem(
                "IC",
                "🤖 BOT REGISTER DISCORD",
                "Cara Membuat Akun & Karakter IC Lewat BOT REGISTER DISCORD ExSAMP (Otomatis & Instan)",
                "Pendaftaran warga baru di ExSAMP menggunakan sistem BOT REGISTER otomatis (BUKAN formulir teks manual):\n" +
                        "1. Masuk ke server Discord resmi ExSAMP (klik tombol di bawah).\n" +
                        "2. Masuk ke channel #bot-register atau #register-warga.\n" +
                        "3. Ketik perintah slash: /register pada kotak chat.\n" +
                        "4. Bot Register ExSAMP akan merespons dan menampilkan form interaktif:\n" +
                        "   • Nama Karakter: Format Firstname_Lastname (Wajib huruf kapital di awal, contoh: Leonardo_Vincenzo)\n" +
                        "   • Asal Negara & Tanggal Lahir Karakter (contoh: Indonesia, 15/08/1998)\n" +
                        "   • Jenis Kelamin: Laki-laki / Perempuan\n" +
                        "5. Klik tombol 'Submit' pada bot. Bot akan memverifikasi dan mendaftarkan karakter Anda SECARA INSTAN!\n" +
                        "6. Salin nama karakter tersebut ke tab Play di Launcher ExSAMP dan Anda langsung bisa masuk bermain!",
                "Buka Bot Register Discord",
                Utils.discord
        ));

        // 2. Tutorial IC via Web UCP
        fullList.add(new TutorialItem(
                "IC",
                "🌐 DAFTAR WEB UCP",
                "Tutorial Registrasi Akun & Karakter via Web UCP ExSAMP",
                "Selain lewat Bot Discord, Anda juga bisa mendaftar lewat Website UCP resmi ExSAMP:\n" +
                        "1. Kunjungi website resmi ExSAMP (klik tombol di bawah).\n" +
                        "2. Klik menu 'Register / Buat Akun Baru'.\n" +
                        "3. Masukkan Email aktif, Username UCP, dan Password akun Anda.\n" +
                        "4. Buka email Anda untuk verifikasi aktivasi akun.\n" +
                        "5. Login ke Dashboard UCP, lalu klik 'Create Character' untuk mendaftarkan nama IC.\n" +
                        "6. Nama karakter Anda langsung tersinkronisasi ke server game!",
                "Kunjungi Website UCP",
                Utils.web
        ));

        // 3. Aturan Nama Karakter
        fullList.add(new TutorialItem(
                "IC",
                "👤 ATURAN NAMA IC",
                "Panduan Standar Nama Karakter Roleplay (Roleplay Name Guidelines)",
                "• Wajib menggunakan format Nama_Belakang dengan tanda pemisah underscore (contoh: Arthur_Morgan, Kenji_Sato, Reza_Pratama).\n" +
                        "• DILARANG menggunakan nama tokoh terkenal / selebriti / politisi (contoh: Cristiano_Ronaldo, Jokowi dilarang).\n" +
                        "• DILARANG menggunakan nama anime / kartun (contoh: Naruto_Uzumaki, Monkey_D_Luffy dilarang).\n" +
                        "• DILARANG menggunakan nama ejekan, angka, atau troll (contoh: Udin_Sedunia, Agus_Kotak, Player_123 dilarang).\n" +
                        "• Gunakan nama realistis yang mencerminkan asal budaya dan latar belakang karakter Anda.",
                "Konsultasi Nama di Discord",
                Utils.discord
        ));

        // 4. Multi-Touch 3 Jari++ (Claw Grip) & Block Punch
        fullList.add(new TutorialItem(
                "MOBILADOR",
                "🎮 KONTROL 3 JARI++",
                "Panduan Multi-Touch 3 Jari++ (Claw Grip) untuk Block Punch & Sprint",
                "Launcher ExSAMP telah disempurnakan dengan ISOLASI MULTI-TOUCH 3 JARI++ (Claw Grip):\n" +
                        "• Jari 1 (Telunjuk Kanan): Menahan tombol DEF / Block Punch untuk bertahan dari serangan lawan.\n" +
                        "• Jari 2 (Jempol Kiri): Menggerakkan Analog Lari untuk maju, mundur, dan bermanuver.\n" +
                        "• Jari 3 (Jempol Kanan): Menekan tombol Sprint / Pukul / Lompat serta menggeser kamera.\n" +
                        "• Tidak ada bentrok antar tombol: Tombol sprint tidak akan hilang atau terlepas saat menahan tombol Block Punch berkat isolasi pointer sentuhan!",
                "Diskusi Trik Claw di Discord",
                Utils.discord
        ));

        // 5. Custom Kontrol In-Game Tanpa Reset (Adjustable.cfg)
        fullList.add(new TutorialItem(
                "MOBILADOR",
                "⚙️ CUSTOM KONTROL",
                "Cara Custom Tata Letak Tombol In-Game Tanpa Reset (Adjustable.cfg)",
                "Anda dapat mengatur letak dan ukuran semua tombol kontrol di dalam game tanpa khawatir reset:\n" +
                        "1. Saat di dalam game, tekan tombol Pause (pojok kanan atas) -> Pilih Options -> Controller Setup -> Redefine Controls.\n" +
                        "2. Geser dan atur ukuran tombol GTA SA (Sprint, Jump, Attack, Analog, Horn, dll) sesuai kenyamanan jari Anda.\n" +
                        "3. Untuk tombol DEF (Block Punch): Anda bisa menggeser posisinya, dan ketuk 2x (double-tap) untuk mengubah ukurannya (Kecil, Normal, Besar, Ekstra Besar).\n" +
                        "4. Tekan tombol Simpan / Centang di pojok kanan bawah.\n" +
                        "5. Pengaturan otomatis tersimpan permanen di Adjustable.cfg dan selalu aktif saat bermain!",
                "Panduan Kontrol di Discord",
                Utils.discord
        ));

        // 6. In-Game Chat Editor (Drag & Drop Interaktif)
        fullList.add(new TutorialItem(
                "TROUBLESHOOT",
                "💬 IN-GAME CHAT EDITOR",
                "Mode Geser & Ubah Ukuran Chat Langsung dengan Jari (/editchat)",
                "Kini Anda bisa MENGGESER LANGSUNG (Drag & Drop) posisi chat di layar menggunakan jari:\n" +
                        "1. Masuk ke dalam game, lalu ketik perintah: /editchat (atau /dragchat) pada kotak chat.\n" +
                        "2. Kotak chat akan menampilkan bingkai emas interaktif bertuliskan '✥ TAHAN & GESER UNTUK PINDAH CHAT ✥'.\n" +
                        "3. Sentuh dan tahan area kotak chat, lalu GESER ke posisi mana pun di layar yang Anda inginkan (bebas tanpa perlu hitung koordinat!).\n" +
                        "4. Gunakan tombol toolbar interaktif di bawah chat:\n" +
                        "   • [- Baris] & [+ Baris] : Mengatur jumlah baris teks chat (5 - 20 baris).\n" +
                        "   • [- Lebar] & [+ Lebar] : Mengatur lebar bidang chat agar pas dengan layar HP Anda.\n" +
                        "   • [SIMPAN] : Menyimpan tata letak permanen ke settings.json dan menutup mode edit.\n" +
                        "   • [RESET] : Mengembalikan posisi dan ukuran chat ke setelan awal pabrik.\n" +
                        "5. Anda juga bisa mengetik /editchat lagi untuk menutup & menyimpan posisi secara otomatis!",
                "Tanya Tips Chat di Discord",
                Utils.discord
        ));

        // 7. Daftar Perintah Client In-Game (Client Commands /clientcmds)
        fullList.add(new TutorialItem(
                "TROUBLESHOOT",
                "📜 CLIENT COMMANDS",
                "Daftar Lengkap Perintah Client In-Game ExSAMP (/clientcmds)",
                "Berikut daftar perintah resmi client yang dapat Anda gunakan di dalam game:\n" +
                        "• /editchat (/dragchat) : Mengaktifkan mode geser interaktif untuk memindahkan & mengatur ukuran chat langsung dengan jari di layar.\n" +
                        "• /launcher (/menu) : Kembali ke menu Launcher ExSAMP secara instan tanpa perlu menutup/restart aplikasi.\n" +
                        "• /quit (/q) : Keluar dari game secara aman.\n" +
                        "• /timestamp : Mengaktifkan atau mematikan tampilan waktu/jam [HH:MM:SS] di depan setiap pesan chat.\n" +
                        "• /clearmychat : Membersihkan layar chat dari riwayat pesan yang menumpuk.\n" +
                        "• /dl : Mengaktifkan Debug Labels untuk melihat ID kendaraan, health, dan informasi teknis kendaraan sekitar.\n" +
                        "• /dw : Mengaktifkan atau mematikan Death Window (notifikasi riwayat kematian).\n" +
                        "• /save : Menyimpan titik koordinat posisi karakter saat ini ke file savedpositions.txt.\n" +
                        "• /rcon : Login ke antarmuka konsol admin (Khusus Staff/Admin ExSAMP).\n" +
                        "• /clientcmds : Menampilkan bantuan daftar perintah client ini di layar chat in-game.",
                "Buka Discord Support",
                Utils.discord
        ));

        // 7. Voice Chat
        fullList.add(new TutorialItem(
                "VOICE",
                "🎙️ VOICE & PENGATURAN",
                "Cara Mengaktifkan & Setting Proximity Voice Chat In-Game",
                "1. Pastikan izin mikrofon ('Record Audio') telah diizinkan pada aplikasi ExSAMP.\n" +
                        "2. Saat berada di dalam game, Anda akan melihat ikon mikrofon di sisi layar.\n" +
                        "3. Tekan dan tahan tombol mikrofon untuk berbicara secara proximity (suara terdengar oleh pemain di sekitar).\n" +
                        "4. Jika suara tidak terdengar atau feedback:\n" +
                        "   • Buka tab Settings di Launcher -> Pastikan opsi Voice Chat aktif (ON).\n" +
                        "   • Gunakan headset/earphone agar suara jernih dan tidak bergema.\n" +
                        "   • Ketik /v settings di in-game chat untuk mengatur volume suara lawan bicara.",
                "Buka Discord Support",
                Utils.discord
        ));

        // 8. Jobs / Pekerjaan Pemula
        fullList.add(new TutorialItem(
                "JOBS",
                "💼 PEKERJAAN & EKONOMI",
                "Panduan Pekerjaan Warga Baru (Sidejob) Menghasilkan Uang Cepat",
                "Sebagai warga baru, Anda dapat langsung bekerja legal tanpa perlu mendaftar faksi:\n" +
                        "• Sweeper (Pembersih Jalan): Datang ke markas Unity Station, sewa mobil pembersih dan ikuti rute checkpoint jalanan.\n" +
                        "• Taksi Driver: Ambil mobil taksi di pangkalan, aktifkan argo dengan /fare, dan antarkan penumpang ke tujuan.\n" +
                        "• Trucker: Beli atau sewa truk Benson/Linerunner, ambil muatan crate di pelabuhan lalu antar ke gudang pabrik.\n" +
                        "• Lumberjack: Pergi ke hutan Flint County, tebang pohon kayu dan jual ke pabrik pengolahan kayu.",
                "Lihat Info Gaji di Discord",
                Utils.discord
        ));

        // 9. Faksi Legal (Polisi & Medis)
        fullList.add(new TutorialItem(
                "JOBS",
                "💼 PEKERJAAN & FACTION",
                "Syarat & Cara Bergabung Faksi Resmi (SAPD Polisi & SAFD Medis)",
                "1. Syarat Utama: Karakter minimal Level 3, riwayat perilaku bersih (tidak ada catatan kriminal), dan memiliki lisensi mengemudi.\n" +
                        "2. Buka Discord atau Website ExSAMP pada kategori #recruitment-faction.\n" +
                        "3. Ikuti pembukaan pendaftaran akademi kepolisian (SAPD) atau dinas medis (SAFD).\n" +
                        "4. Ikuti tes interview lisan dan tes praktik lapangan di kantor pusat Los Santos.\n" +
                        "5. Lulus pendidikan akademi dan dapatkan seragam dinas, gaji tetap, dan fasilitas kendaraan dinas!",
                "Cek Pendaftaran Faksi",
                Utils.discord
        ));

        // 10. Mobilador (Keyboard & Mouse)
        fullList.add(new TutorialItem(
                "MOBILADOR",
                "⌨️ KEYBOARD & MOBILADOR",
                "Panduan Bermain dengan Keyboard & Mouse (Mobilador Support Bawaan)",
                "Launcher ExSAMP v1.0 sudah memiliki sistem DUKUNGAN MOBILADOR OTOMATIS bawaan:\n" +
                        "• Kursor Mouse Otomatis Tersembunyi: Saat Anda bergerak atau mengarahkan kamera, kursor mouse otomatis hilang seperti di SA-MP PC!\n" +
                        "• Kursor Otomatis Muncul: Saat ada Dialog server, TextDraw klik, atau Menu Pause, kursor mouse otomatis muncul agar Anda bisa klik tombol dengan mudah.\n" +
                        "• Tidak memerlukan aplikasi mapping tombol tambahan untuk fungsi kursor ini.\n" +
                        "• Tombol W, A, S, D untuk bergerak, Spasi untuk sprint, F / Enter untuk masuk kendaraan, T untuk buka chat, dan Esc untuk pause menu.",
                "Tanya Pengaturan Mobilador",
                Utils.discord
        ));

        // 11. Troubleshooting / Masalah Teknis
        fullList.add(new TutorialItem(
                "TROUBLESHOOT",
                "🛠️ MASALAH TEKNIS",
                "Solusi Mengatasi Game Crash, FC (Force Close), atau Layar Hitam",
                "1. Jika game langsung keluar saat ditekan 'MAINKAN SEKARANG':\n" +
                        "   • Pastikan izin penyimpanan dan mikrofon sudah aktif di Pengaturan HP -> Aplikasi -> ExSAMP.\n" +
                        "   • Buka Settings Launcher -> Atur SA-MP Version ke 0.3.7-R4.\n" +
                        "2. Jika game macet atau lag patah-patah:\n" +
                        "   • Di Pause Menu GTA SA: Atur Visual Effects ke Low/Medium, Draw Distance 40-50%, Frame Limiter OFF.\n" +
                        "   • Buka Settings Launcher -> Aktifkan Display FPS untuk memantau penggunaan RAM HP.\n" +
                        "3. Jika data game korup, buka tab Settings launcher dan unduh ulang Data resmi dari Server kami.",
                "Laporkan Masalah di Discord",
                Utils.discord
        ));

        // 12. Peraturan Roleplay
        fullList.add(new TutorialItem(
                "IC",
                "👤 PERATURAN SERVER",
                "Kamus Peraturan Dasar Roleplay Server (Wajib Dipahami)",
                "• Metagaming (MG): Menggunakan informasi OOC (Discord/WhatsApp) untuk keuntungan karakter IC. (DILARANG)\n" +
                        "• Powergaming (PG): Melakukan tindakan mustahil di dunia nyata atau memaksakan kehendak roleplay kepada lawan tanpa memberi kesempatan membalas. (DILARANG)\n" +
                        "• Deathmatching (DM): Menyerang atau membunuh karakter lain tanpa alasan alur cerita roleplay yang jelas. (DILARANG)\n" +
                        "• New Life Rule (NLR): Karakter yang tewas (Player Kill) melupakan seluruh kejadian sebelum kematiannya dan dilarang kembali ke lokasi kejadian selama 30 menit.",
                "Baca Rules Lengkap di Web",
                Utils.web
        ));

    }

    private void openUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static class TutorialItem {
        public final String categoryKey;
        public final String categoryLabel;
        public final String title;
        public final String body;
        public final String actionText;
        public final String actionUrl;
        public boolean isExpanded = false;

        public TutorialItem(String categoryKey, String categoryLabel, String title, String body, String actionText, String actionUrl) {
            this.categoryKey = categoryKey;
            this.categoryLabel = categoryLabel;
            this.title = title;
            this.body = body;
            this.actionText = actionText;
            this.actionUrl = actionUrl;
        }
    }

    public static class TutorialAdapter extends RecyclerView.Adapter<TutorialAdapter.ViewHolder> {
        private final List<TutorialItem> items;
        private final ActionClickListener listener;

        public interface ActionClickListener {
            void onActionClick(String url);
        }

        public TutorialAdapter(List<TutorialItem> items, ActionClickListener listener) {
            this.items = items;
            this.listener = listener;
        }

        public void updateData(List<TutorialItem> newItems) {
            items.clear();
            items.addAll(newItems);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.layout_support_card, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            TutorialItem item = items.get(position);
            holder.categoryTag.setText(item.categoryLabel);
            holder.title.setText(item.title);
            holder.body.setText(item.body);
            holder.btnAction.setText(item.actionText);

            holder.contentLayout.setVisibility(item.isExpanded ? View.VISIBLE : View.GONE);
            holder.arrowIcon.setRotation(item.isExpanded ? 180f : 0f);

            holder.headerLayout.setOnClickListener(v -> {
                item.isExpanded = !item.isExpanded;
                notifyItemChanged(position);
            });

            holder.btnAction.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onActionClick(item.actionUrl);
                }
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            View headerLayout;
            View contentLayout;
            TextView categoryTag;
            TextView title;
            TextView body;
            TextView btnAction;
            ImageView arrowIcon;

            public ViewHolder(@NonNull View itemView) {
                super(itemView);
                headerLayout = itemView.findViewById(R.id.header_layout);
                contentLayout = itemView.findViewById(R.id.content_layout);
                categoryTag = itemView.findViewById(R.id.category_tag);
                title = itemView.findViewById(R.id.support_title);
                body = itemView.findViewById(R.id.support_body);
                btnAction = itemView.findViewById(R.id.btn_action);
                arrowIcon = itemView.findViewById(R.id.arrow_icon);
            }
        }
    }

    public static class FAQItem {
        private final String question;
        private final String answer;

        public FAQItem(String question, String answer) {
            this.question = question;
            this.answer = answer;
        }

        public String getQuestion() {
            return question;
        }

        public String getAnswer() {
            return answer;
        }
    }
}
