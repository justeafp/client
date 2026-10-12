package ro.alynsampmobile.launcher.ui.fragment;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.joom.paranoid.Obfuscate;

import java.util.ArrayList;
import java.util.List;

import ro.alynsampmobile.launcher.R;
import ro.alynsampmobile.launcher.utils.Utils;

@Obfuscate
public class SupportPageFragment extends Fragment {

    private RecyclerView recyclerView;
    private TutorialAdapter adapter;
    private final List<TutorialItem> fullList = new ArrayList<>();
    private String selectedCategory = "ALL";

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

        adapter = new TutorialAdapter(new ArrayList<>(fullList), this::openUrl);
        recyclerView.setAdapter(adapter);

        // Tab click listeners
        tabAll.setOnClickListener(v -> setCategory("ALL", tabAll));
        tabIc.setOnClickListener(v -> setCategory("IC", tabIc));
        tabVoice.setOnClickListener(v -> setCategory("VOICE", tabVoice));
        tabJobs.setOnClickListener(v -> setCategory("JOBS", tabJobs));
        tabMobilador.setOnClickListener(v -> setCategory("MOBILADOR", tabMobilador));
        tabTroubleshoot.setOnClickListener(v -> setCategory("TROUBLESHOOT", tabTroubleshoot));

        // Discord footer click
        TextView discordText = view.findViewById(R.id.discordText);
        if (discordText != null) {
            discordText.setOnClickListener(v -> openUrl(Utils.discord));
        }

        return view;
    }

    private void setCategory(String category, TextView selectedTab) {
        selectedCategory = category;

        // Reset all tabs
        int unselectedBg = R.drawable.bg_input_field;
        int unselectedColor = 0xFFA0A0B0;
        int selectedBg = R.drawable.round_back_navbg;
        int selectedColor = 0xFFFFFFFF;

        tabAll.setBackgroundResource(unselectedBg);
        tabAll.setTextColor(unselectedColor);
        tabIc.setBackgroundResource(unselectedBg);
        tabIc.setTextColor(unselectedColor);
        tabVoice.setBackgroundResource(unselectedBg);
        tabVoice.setTextColor(unselectedColor);
        tabJobs.setBackgroundResource(unselectedBg);
        tabJobs.setTextColor(unselectedColor);
        tabMobilador.setBackgroundResource(unselectedBg);
        tabMobilador.setTextColor(unselectedColor);
        tabTroubleshoot.setBackgroundResource(unselectedBg);
        tabTroubleshoot.setTextColor(unselectedColor);

        selectedTab.setBackgroundResource(selectedBg);
        selectedTab.setTextColor(selectedColor);

        filterList();
    }

    private void filterList() {
        if ("ALL".equals(selectedCategory)) {
            adapter.updateData(new ArrayList<>(fullList));
        } else {
            List<TutorialItem> filtered = new ArrayList<>();
            for (TutorialItem item : fullList) {
                if (item.categoryKey.equals(selectedCategory)) {
                    filtered.add(item);
                }
            }
            adapter.updateData(filtered);
        }
    }

    private void initTutorialData() {
        fullList.clear();

        // 1. Tutorial IC via Discord
        fullList.add(new TutorialItem(
                "IC",
                "👤 BIKIN KARAKTER & IC",
                "Tutorial Cara Membuat Karakter IC (In-Character) Lewat Discord CCRP",
                "1. Buka Discord resmi Canda Candu RP (klik tombol di bawah).\n" +
                        "2. Masuk ke channel #request-ic atau #whitelist-karakter.\n" +
                        "3. Salin formulir request yang sudah dipin staf:\n" +
                        "   • Nama IC: Firstname_Lastname (Wajib huruf kapital di awal, contoh: Leonardo_Vincenzo)\n" +
                        "   • Jenis Kelamin & Tanggal Lahir Karakter\n" +
                        "   • Cerita / Backstory singkat karakter (minimal 3-5 kalimat)\n" +
                        "4. Kirim dan tunggu verifikasi staf/admin dalam waktu 5-15 menit.\n" +
                        "5. Setelah di-approve, gunakan nama IC tersebut pada menu Play di Launcher ini dan langsung login!",
                "Buka Discord Resmi",
                Utils.discord
        ));

        // 2. Tutorial IC via Web UCP
        fullList.add(new TutorialItem(
                "IC",
                "👤 BIKIN KARAKTER & IC",
                "Tutorial Registrasi Akun & Karakter via Web UCP Canda Candu",
                "1. Kunjungi website resmi CCRP (klik tombol di bawah).\n" +
                        "2. Klik menu 'Register / Daftar Akun Baru'.\n" +
                        "3. Masukkan Email aktif, Username UCP, dan Password yang aman.\n" +
                        "4. Buka email Anda untuk konfirmasi aktivasi akun.\n" +
                        "5. Setelah login ke UCP Dashboard, klik 'Create Character' untuk mendaftarkan nama IC.\n" +
                        "6. Nama karakter Anda langsung tersinkronisasi ke server dan siap dimainkan!",
                "Kunjungi Website UCP",
                Utils.web
        ));

        // 3. Aturan Nama Karakter
        fullList.add(new TutorialItem(
                "IC",
                "👤 BIKIN KARAKTER & IC",
                "Aturan Pembuatan Nama Karakter (Roleplay Name Guidelines)",
                "• Wajib menggunakan format Nama_Belakang dengan underscore (contoh: Arthur_Morgan, Kenji_Sato).\n" +
                        "• DILARANG menggunakan nama tokoh terkenal / artis / kartun (contoh: Cristiano_Ronaldo, Naruto dilarang).\n" +
                        "• DILARANG menggunakan nama ejekan atau troll (contoh: Udin_Sedunia, Agus_Kotak dilarang).\n" +
                        "• Gunakan nama yang realistis dan sesuai dengan asal kebangsaan karakter yang Anda perankan.",
                "Konsultasi Nama di Discord",
                Utils.discord
        ));

        // 4. Voice Chat
        fullList.add(new TutorialItem(
                "VOICE",
                "🎙️ VOICE & PENGATURAN",
                "Cara Mengaktifkan & Setting Proximity Voice Chat In-Game",
                "1. Pastikan izin mikrofon ('Record Audio') telah diizinkan pada aplikasi Canda Candu.\n" +
                        "2. Saat berada di dalam game, Anda akan melihat ikon mikrofon di sisi layar.\n" +
                        "3. Tekan dan tahan tombol mikrofon untuk berbicara secara proximity (suara terdengar oleh pemain di sekitar).\n" +
                        "4. Jika suara tidak terdengar atau feedback:\n" +
                        "   • Buka tab Settings di Launcher -> Pastikan opsi Voice Chat aktif (ON).\n" +
                        "   • Gunakan headset/earphone agar suara jernih dan tidak bergema.\n" +
                        "   • Ketik /v settings di in-game chat untuk mengatur volume suara lawan bicara.",
                "Buka Discord Support",
                Utils.discord
        ));

        // 5. Jobs / Pekerjaan Pemula
        fullList.add(new TutorialItem(
                "JOBS",
                "💼 PEKERJAAN & FACTION",
                "Panduan Pekerjaan Warga Baru (Sidejob) Menghasilkan Uang Cepat",
                "Sebagai warga baru, Anda dapat langsung bekerja legal tanpa perlu mendaftar faksi:\n" +
                        "• Sweeper (Pembersih Jalan): Datang ke markas Unity Station, sewa mobil pembersih dan ikuti rute checkpoint jalanan.\n" +
                        "• Taksi Driver: Ambil mobil taksi di pangkalan, aktifkan argo dengan /fare, dan antarkan penumpang ke tujuan.\n" +
                        "• Trucker: Beli atau sewa truk Benson/Linerunner, ambil muatan crate di pelabuhan lalu antar ke gudang pabrik.\n" +
                        "• Lumberjack: Pergi ke hutan Flint County, tebang pohon kayu dan jual ke pabrik pengolahan kayu.",
                "Lihat Info Gaji di Discord",
                Utils.discord
        ));

        // 6. Faksi Legal (Polisi & Medis)
        fullList.add(new TutorialItem(
                "JOBS",
                "💼 PEKERJAAN & FACTION",
                "Syarat & Cara Bergabung Faksi Resmi (SAPD Polisi & SAFD Medis)",
                "1. Syarat Utama: Karakter minimal Level 3, riwayat perilaku bersih (tidak ada catatan kriminal), dan memiliki lisensi mengemudi.\n" +
                        "2. Buka Discord atau Website CCRP pada kategori #recruitment-faction.\n" +
                        "3. Isi formulir pendaftaran akademi kepolisian (SAPD) atau medis (SAFD).\n" +
                        "4. Ikuti tes interview lisan dan tes praktik lapangan di kantor pusat Los Santos.\n" +
                        "5. Lulus pendidikan akademi dan dapatkan seragam dinas, gaji tetap, dan fasilitas dinas!",
                "Cek Pendaftaran Faksi",
                Utils.discord
        ));

        // 7. Mobilador (Keyboard & Mouse)
        fullList.add(new TutorialItem(
                "MOBILADOR",
                "⌨️ KEYBOARD & MOBILADOR",
                "Panduan Bermain dengan Keyboard & Mouse (Mobilador Support Bawaan)",
                "Launcher Canda Candu RP v1.0 sudah memiliki sistem DUKUNGAN MOBILADOR OTOMATIS bawaan:\n" +
                        "• Kursor Mouse Otomatis Tersembunyi: Saat Anda bergerak atau mengarahkan kamera, kursor mouse otomatis hilang seperti di SA-MP PC!\n" +
                        "• Kursor Otomatis Muncul: Saat ada Dialog server, TextDraw klik, atau Menu Pause, kursor mouse otomatis muncul agar Anda bisa klik tombol dengan mudah.\n" +
                        "• Tidak memerlukan aplikasi mapping tombol tambahan untuk fungsi kursor ini.\n" +
                        "• Tombol W, A, S, D untuk bergerak, Spasi untuk sprint, F / Enter untuk masuk kendaraan, T untuk buka chat, dan Esc untuk pause menu.",
                "Tanya Pengaturan Mobilador",
                Utils.discord
        ));

        // 8. Troubleshooting / Masalah Teknis
        fullList.add(new TutorialItem(
                "TROUBLESHOOT",
                "🛠️ MASALAH TEKNIS",
                "Solusi Mengatasi Game Crash, FC (Force Close), atau Layar Hitam",
                "1. Jika game langsung keluar saat ditekan 'MAINKAN SEKARANG':\n" +
                        "   • Pastikan izin penyimpanan dan mikrofon sudah aktif di Pengaturan HP -> Aplikasi -> Canda Candu.\n" +
                        "   • Buka Settings Launcher -> Atur SA-MP Version ke 0.3.7-R4.\n" +
                        "2. Jika game macet atau lag berat:\n" +
                        "   • Turunkan resolusi draw distance di menu pengaturan in-game GTA SA.\n" +
                        "   • Nonaktifkan mod cleo berat yang tidak kompatibel.\n" +
                        "3. Jika data game korup, buka launcher dan unduh ulang Data Full dari server VPS resmi kami.",
                "Laporkan Masalah di Discord",
                Utils.discord
        ));

        // 9. Peraturan Roleplay
        fullList.add(new TutorialItem(
                "IC",
                "👤 BIKIN KARAKTER & IC",
                "Kamus Peraturan Dasar Roleplay Server (Wajib Dipahami)",
                "• Metagaming (MG): Menggunakan info OOC (seperti Discord/WA) untuk keuntungan karakter IC. (Dilarang)\n" +
                        "• Powergaming (PG): Melakukan tindakan mustahil di dunia nyata atau memaksakan kehendak roleplay kepada lawan. (Dilarang)\n" +
                        "• Deathmatching (DM): Menyerang atau membunuh pemain lain tanpa alasan roleplay yang jelas. (Dilarang)\n" +
                        "• New Life Rule (NLR): Karakter yang tewas (PK) melupakan seluruh kejadian sebelum kematiannya dan dilarang kembali ke lokasi kejadian selama 30 menit.",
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
