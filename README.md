# DailyKids-cs3

Repository template ekstensi Cloudstream 3 (`.cs3`) khusus anak-anak untuk **Daily Stream** dan **Cloudstream**.

## Struktur
- `DailyKids/src/main/kotlin/com/dailykids/DailyKidsPlugin.kt` — registrasi plugin
- `DailyKids/src/main/kotlin/com/dailykids/DailyKidsProvider.kt` — `MainAPI` dengan daftar kurasi kategori anak & ekstraksi link via Piped API
- `.github/workflows/build.yml` — otomatis membangun `.cs3`, `plugins.json`, dan `repo.json` ke branch `builds`

## Cara Deploy ke GitHub
1. Buat repository **Public** baru di GitHub (mis. `DailyKids-cs3`).
2. Push isi folder ini ke branch `main`.
3. Buka **Settings → Actions → General → Workflow permissions**, pilih **Read and write permissions**, lalu **Save**.
4. Di `build.gradle.kts`, ganti `YourGitHubUsername/DailyKids-cs3` dengan `UsernameGitHub/NamaRepo` kamu.
5. Jalankan atau tunggu workflow **Build Cloudstream Extensions** selesai.
6. Tambahkan URL repository berikut ke **Daily Stream** atau **Cloudstream**:
   ```
   https://raw.githubusercontent.com/<USERNAME>/DailyKids-cs3/builds/repo.json
   ```

## Menambah Video / Channel Anak
Edit `curatedCatalog` di `DailyKidsProvider.kt`, lalu commit & push. GitHub Actions akan otomatis membangun ulang `DailyKids.cs3`.
