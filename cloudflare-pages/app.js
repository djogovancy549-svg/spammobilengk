const SERVER_URL =
  "https://script.google.com/macros/s/AKfycbxYWADoBt-yu4KYkiStuMTk_r0Xdv2Hd8LaT5H0DlDpZvadMME8ZYwAthuynBqWuUwj/exec";

const DEFAULT_OFFICE = {
  latitude: -8.56070875531895,
  longitude: 121.267760083599,
  radiusMeters: 35,
  deadline: "08:00",
};

const SESSIONS = [
  { id: "first", label: "Sesi 1 (Pagi)", timeRange: "07:00 – 08:00 WITA" },
  { id: "second", label: "Sesi 2 (Siang)", timeRange: "12:00 – 13:00 WITA" },
  { id: "third", label: "Sesi 3 (Sore)", timeRange: "15:00 – 22:00 WITA" },
];

const DEFAULT_BANNERS = [
  {
    title: "Tirta Nagekeo Berseri",
    subtitle: "Pelayanan air minum bersih dan aman untuk masyarakat Nagekeo.",
    bg: "linear-gradient(135deg, #073f60, #1496b7)",
  },
  {
    title: "Disiplin Presensi 3 Sesi",
    subtitle: "Catat kehadiran Pagi, Siang, dan Sore tepat waktu setiap hari kerja.",
    bg: "linear-gradient(135deg, #0b5d8a, #1d8a99)",
  },
  {
    title: "Penugasan & Laporan Lapangan",
    subtitle: "Pantau tugas harian dan kirim dokumentasi foto langsung dari lapangan.",
    bg: "linear-gradient(135deg, #104e70, #2a9d8f)",
  },
  {
    title: "Validasi Koordinat GPS",
    subtitle: "Pastikan GPS aktif saat melakukan absen kantor atau titik lapangan.",
    bg: "linear-gradient(135deg, #163a5f, #1b6ca8)",
  },
  {
    title: "Evaluasi Kinerja Bulanan",
    subtitle: "Kehadiran, ketepatan waktu, lokasi, dan penyelesaian tugas tercatat otomatis.",
    bg: "linear-gradient(135deg, #0d3b66, #277da1)",
  },
];

const STORAGE_KEYS = {
  LAST_ID: "spam_last_id",
  SESSION: "spam_session_v1",
  PROFILE_PHOTO: "spam_profile_photo_",
  BANNERS: "spam_banners_v1",
};

const state = {
  token: "",
  staff: null,
  officeConfig: { ...DEFAULT_OFFICE },
  page: "home",
  attendance: [],
  tasks: [],
  assignees: [],
  performance: null,
  perfPeriod: currentPeriodYmd(),
  selectedType: "office",
  selectedSession: detectCurrentSession().id,
  gps: null,
  gpsLoading: false,
  gpsError: "",
  pendingPhotos: [],
  submitting: false,
  bannerIndex: 0,
  banners: loadBanners(),
  profilePhotoDataUrl: null,
  drawerOpen: false,
};

let bannerTimer = null;
let toastTimer = null;

function currentPeriodYmd() {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}`;
}

function detectCurrentSession() {
  const now = new Date();
  const mins = now.getHours() * 60 + now.getMinutes();
  if (mins >= 7 * 60 && mins < 8 * 60) return SESSIONS[0];
  if (mins >= 12 * 60 && mins < 13 * 60) return SESSIONS[1];
  if (mins >= 15 * 60 && mins <= 22 * 60) return SESSIONS[2];
  return mins < 11 * 60 ? SESSIONS[0] : mins < 15 * 60 ? SESSIONS[1] : SESSIONS[2];
}

function sessionLabelForDate(date) {
  const mins = date.getHours() * 60 + date.getMinutes();
  if (mins >= 7 * 60 && mins < 8 * 60) return SESSIONS[0].label;
  if (mins >= 12 * 60 && mins < 13 * 60) return SESSIONS[1].label;
  if (mins >= 15 * 60 && mins <= 22 * 60) return SESSIONS[2].label;
  return null;
}

function loadBanners() {
  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEYS.BANNERS) || "null");
    if (Array.isArray(saved) && saved.length === 5) return saved;
  } catch (_) {}
  return DEFAULT_BANNERS.map((b) => ({ ...b, image: null }));
}

function saveBanners() {
  try {
    localStorage.setItem(STORAGE_KEYS.BANNERS, JSON.stringify(state.banners));
  } catch (_) {
    showToast("Memori browser penuh. Gunakan gambar banner berukuran lebih kecil.");
  }
}

function showToast(msg) {
  const el = document.getElementById("toast");
  if (!el) return;
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.add("hidden"), 3600);
}

function esc(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function safeHttpsUrl(rawUrl) {
  try {
    const u = new URL(String(rawUrl || "").trim());
    if (u.protocol !== "https:") return null;
    const host = u.hostname.toLowerCase();
    const allowed = [
      "drive.google.com",
      "docs.google.com",
      "lh3.googleusercontent.com",
      "maps.google.com",
      "script.google.com",
      "script.googleusercontent.com",
    ];
    if (
      allowed.some((d) => host === d || host.endsWith("." + d)) ||
      (host === "www.google.com" && u.pathname.startsWith("/maps"))
    ) {
      return u.toString();
    }
    return null;
  } catch (_) {
    return null;
  }
}

function safeImageDataUrl(raw) {
  const s = String(raw || "").trim();
  return /^data:image\/(png|jpeg|jpg|webp);base64,[A-Za-z0-9+/=]+$/i.test(s)
    ? s
    : null;
}

let loginFailCount = 0;
let loginLockUntil = 0;

function distanceMeters(lat1, lon1, lat2, lon2) {
  const R = 6371000;
  const rad = Math.PI / 180;
  const dLat = (lat2 - lat1) * rad;
  const dLon = (lon2 - lon1) * rad;
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(lat1 * rad) * Math.cos(lat2 * rad) * Math.sin(dLon / 2) ** 2;
  return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

function parseServerDate(raw) {
  if (!raw) return null;
  const s = String(raw).trim();
  const normalized = /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}/.test(s)
    ? s.replace(" ", "T")
    : s;
  const d = new Date(normalized);
  return Number.isFinite(d.getTime()) ? d : null;
}

function formatDateTime(d) {
  if (!(d instanceof Date) || !Number.isFinite(d.getTime())) return "-";
  return d.toLocaleString("id-ID", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function formatDateOnly(d) {
  if (!(d instanceof Date) || !Number.isFinite(d.getTime())) return "-";
  return d.toLocaleDateString("id-ID", {
    day: "2-digit",
    month: "short",
    year: "numeric",
  });
}

function isSameDay(a, b) {
  return (
    a.getFullYear() === b.getFullYear() &&
    a.getMonth() === b.getMonth() &&
    a.getDate() === b.getDate()
  );
}

function isLeader() {
  const role = String(state.staff?.role || "").toUpperCase();
  return role === "PIMPINAN" || role === "ADMIN";
}

function isUnknownActionError(err) {
  const msg = String(err?.message || "");
  return (
    /permintaan tidak dikenal/i.test(msg) || /aksi tidak dikenal/i.test(msg)
  );
}

async function postAppsScript(payload) {
  // Uses text/plain so the browser makes a CORS simple POST without OPTIONS preflight
  let res;
  try {
    res = await fetch(SERVER_URL, {
      method: "POST",
      headers: { "Content-Type": "text/plain;charset=utf-8" },
      body: JSON.stringify(payload),
      redirect: "follow",
    });
  } catch (e) {
    throw new Error("Gagal terhubung ke server. Periksa koneksi internet Anda.");
  }

  const text = (await res.text()).trim();
  if (!text) {
    throw new Error(`Server mengembalikan respons kosong (HTTP ${res.status}).`);
  }
  if (text.startsWith("<")) {
    throw new Error(
      "Server mengembalikan halaman HTML, bukan JSON. Pastikan akses Web App Apps Script diatur ke Anyone."
    );
  }

  let json;
  try {
    json = JSON.parse(text);
  } catch (_) {
    throw new Error("Format respons server tidak valid.");
  }

  if (!json.ok) {
    const errMsg = json.error || json.msg || "Terjadi kesalahan pada server.";
    if (json.code === "SESI_HABIS" || /sesi berakhir/i.test(errMsg)) {
      handleSessionExpired(errMsg);
      throw new Error(errMsg);
    }
    throw new Error(errMsg);
  }

  return json.data;
}

function handleSessionExpired(msg) {
  state.token = "";
  state.staff = null;
  localStorage.removeItem(STORAGE_KEYS.SESSION);
  showToast(msg || "Sesi berakhir, silakan masuk lagi.");
  render();
}

const api = {
  async login(staffId, pin) {
    const data = await postAppsScript({
      action: "login",
      staffId: staffId.trim(),
      pin: pin.trim(),
    });
    const token = data?.token;
    const rawStaff = data?.staff || data?.user;
    if (!token || !rawStaff) {
      throw new Error("Data login tidak lengkap dari server.");
    }
    const staff = {
      id: rawStaff.id || staffId.trim(),
      name: rawStaff.name || rawStaff.nama || staffId.trim(),
      unit: rawStaff.unit || "-",
      role: rawStaff.role || "STAF",
    };
    const cfg = data?.officeConfig
      ? {
          latitude:
            data.officeConfig.latitude != null
              ? Number(data.officeConfig.latitude)
              : DEFAULT_OFFICE.latitude,
          longitude:
            data.officeConfig.longitude != null
              ? Number(data.officeConfig.longitude)
              : DEFAULT_OFFICE.longitude,
          radiusMeters: Number(
            data.officeConfig.radiusMeters || DEFAULT_OFFICE.radiusMeters
          ),
          deadline: data.officeConfig.deadline || DEFAULT_OFFICE.deadline,
        }
      : { ...DEFAULT_OFFICE };

    return { token, staff, officeConfig: cfg };
  },

  async getAttendance() {
    let rows;
    try {
      rows = await postAppsScript({ action: "listAttendance", token: state.token });
    } catch (e) {
      if (!isUnknownActionError(e)) throw e;
      rows = await postAppsScript({
        name: "listAbsensi",
        token: state.token,
        args: [],
      });
    }
    if (!Array.isArray(rows)) return [];
    return rows.map((o, i) => {
      const time = parseServerDate(o.time || o.waktu) || new Date();
      const tStr = String(o.type || o.jenis || "");
      const type =
        tStr.toLowerCase() === "field" || tStr.toLowerCase() === "pulang"
          ? "field"
          : "office";
      return {
        id: o.id || `${time.getTime()}_${i}`,
        type,
        time,
        staffId: o.staffId || o.id || "",
        staffName: o.staffName || o.nama || "",
        unit: o.unit || "",
        latitude: o.latitude ?? o.lat ?? null,
        longitude: o.longitude ?? o.lng ?? null,
        accuracy: o.accuracy ?? o.akurasi ?? null,
        photoLinks: Array.isArray(o.photoLinks) ? o.photoLinks : [],
        session: sessionLabelForDate(time),
        locationName: o.lokasi || null,
        locationStatus: o.status || null,
      };
    });
  },

  async uploadPhoto(photo) {
    return postAppsScript({
      action: "uploadPhoto",
      token: state.token,
      name: photo.fileName,
      mimeType: "image/jpeg",
      base64: photo.base64,
    });
  },

  async saveAttendance({ type, session, latitude, longitude, accuracy, photos }) {
    const uploadedIds = [];
    for (const p of photos.slice(0, 2)) {
      try {
        const up = await api.uploadPhoto(p);
        if (up?.id) uploadedIds.push(up.id);
      } catch (e) {
        if (isUnknownActionError(e)) break;
        throw e;
      }
    }

    const sendMobile = (photoIds) =>
      postAppsScript({
        action: "saveAttendance",
        token: state.token,
        attendance: {
          type,
          session: session.label,
          latitude,
          longitude,
          accuracy,
          photoIds,
        },
      });

    try {
      await sendMobile(uploadedIds);
    } catch (e) {
      if (
        type === "office" &&
        uploadedIds.length > 0 &&
        /jumlah foto/i.test(e.message)
      ) {
        await sendMobile([]);
        return;
      }
      if (!isUnknownActionError(e)) throw e;
      const jenis = type === "office" ? "Masuk" : "Pulang";
      await postAppsScript({
        name: "absen",
        token: state.token,
        args: [jenis, latitude, longitude, accuracy || 10, Date.now()],
      });
    }
  },

  async listTasks() {
    try {
      const data = await postAppsScript({
        action: "listTasks",
        token: state.token,
      });
      const tasks = (data?.tasks || []).map((t) => ({
        id: t.id,
        title: t.title,
        description: t.description || "",
        staffId: t.staffId,
        staffName: t.staffName,
        dueAt: parseServerDate(t.dueAt),
        status: t.status || "Diberikan",
        report: t.report || "",
      }));
      const staff = (data?.staff || []).map((s) => ({
        id: s.id,
        name: s.name,
        unit: s.unit || "",
      }));
      return { tasks, staff };
    } catch (e) {
      if (!isUnknownActionError(e)) throw e;
      const rows = await postAppsScript({
        name: "listTugas",
        token: state.token,
        args: [],
      });
      const tasks = (Array.isArray(rows) ? rows : []).map((t) => ({
        id: t.id,
        title: t.judul,
        description: t.deskripsi || "",
        staffId: t.idPegawai,
        staffName: t.nama,
        dueAt: parseServerDate(t.tenggat),
        status: t.status || "Belum",
        report: "",
      }));
      let staff = [];
      if (isLeader()) {
        try {
          const list = await postAppsScript({
            name: "listStaf",
            token: state.token,
            args: [],
          });
          staff = (Array.isArray(list) ? list : [])
            .filter((s) => s.aktif === "Aktif")
            .map((s) => ({ id: s.id, name: s.nama, unit: s.unit || "" }));
        } catch (_) {}
      }
      return { tasks, staff };
    }
  },

  async createTask({ staffId, title, description, dueYmd }) {
    try {
      await postAppsScript({
        action: "createTask",
        token: state.token,
        task: {
          staffId,
          title,
          description,
          dueAt: dueYmd ? `${dueYmd}T09:00:00.000Z` : undefined,
        },
      });
    } catch (e) {
      if (!isUnknownActionError(e)) throw e;
      await postAppsScript({
        name: "saveTugas",
        token: state.token,
        args: [
          {
            idPegawai: staffId,
            judul: title,
            deskripsi: description,
            lokasi: "",
            tenggat: dueYmd || "",
            status: "Belum",
          },
        ],
      });
    }
  },

  async acceptTask(taskId) {
    try {
      await postAppsScript({ action: "acceptTask", token: state.token, taskId });
    } catch (e) {
      if (!isUnknownActionError(e)) throw e;
      await postAppsScript({
        name: "setStatus",
        token: state.token,
        args: [taskId, "Proses"],
      });
    }
  },

  async completeTask(taskId, report) {
    try {
      await postAppsScript({
        action: "completeTask",
        token: state.token,
        taskId,
        report,
      });
    } catch (e) {
      if (!isUnknownActionError(e)) throw e;
      await postAppsScript({
        name: "setStatus",
        token: state.token,
        args: [taskId, "Selesai"],
      });
    }
  },

  async verifyTask(taskId, note) {
    try {
      await postAppsScript({
        action: "verifyTask",
        token: state.token,
        taskId,
        note,
      });
    } catch (e) {
      if (!isUnknownActionError(e)) throw e;
      await postAppsScript({
        name: "setStatus",
        token: state.token,
        args: [taskId, "Selesai"],
      });
    }
  },

  async getPerformance(period) {
    const data = await postAppsScript({
      name: "kinerjaSaya",
      token: state.token,
      args: [period],
    });
    const row = data?.row || null;
    const cfg = data?.cfg || {};
    const p = row?.p || {};
    const bobot = cfg.bobot || {};
    return {
      period: data?.periode || period,
      isFinal: !!data?.final,
      hasRowData: !!row,
      workingDays: row?.hk ?? data?.hariKerja ?? 0,
      presentDays: row?.hadir ?? 0,
      absentDays: row?.alpa ?? 0,
      score: row?.nilai ?? 0,
      category: row?.kategori || "-",
      salaryDelayed: !!row?.tundaGaji,
      description: row?.keterangan || "",
      notes: row?.catatan || "",
      cutoffDate: data?.akhir || "",
      attendancePct: p.hadir ?? 0,
      onTimePct: p.tepat ?? 0,
      locationPct: p.lokasi ?? 0,
      checkoutPct: p.pulang ?? 0,
      tasksPct: p.tugas ?? 0,
      weights: {
        hadir: bobot.hadir ?? 35,
        tepat: bobot.tepat ?? 20,
        lokasi: bobot.lokasi ?? 15,
        pulang: bobot.pulang ?? 10,
        tugas: bobot.tugas ?? 20,
      },
    };
  },
};

function compressImageFile(file, maxDim = 1280, quality = 0.78) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(new Error("Gagal membaca file gambar."));
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => reject(new Error("File gambar tidak valid."));
      img.onload = () => {
        const scale = Math.min(1, maxDim / Math.max(img.width, img.height));
        const w = Math.max(1, Math.round(img.width * scale));
        const h = Math.max(1, Math.round(img.height * scale));
        const canvas = document.createElement("canvas");
        canvas.width = w;
        canvas.height = h;
        const ctx = canvas.getContext("2d");
        ctx.drawImage(img, 0, 0, w, h);
        const dataUrl = canvas.toDataURL("image/jpeg", quality);
        const base64 = dataUrl.split(",")[1];
        resolve({
          fileName: file.name.replace(/\.[^.]+$/, "") + ".jpg",
          dataUrl,
          base64,
        });
      };
      img.src = reader.result;
    };
    reader.readAsDataURL(file);
  });
}

async function refreshAllData() {
  if (!state.token) return;
  const tasks = [
    api.getAttendance().then((list) => {
      state.attendance = list;
    }),
    api.listTasks().then((res) => {
      state.tasks = res.tasks;
      state.assignees = res.staff;
    }),
    api
      .getPerformance(state.perfPeriod)
      .then((perf) => {
        state.performance = perf;
      })
      .catch(() => {}),
  ];
  await Promise.allSettled(tasks);
  render();
}

function requestGpsLocation() {
  if (!navigator.geolocation) {
    state.gpsError = "Browser Anda tidak mendukung akses lokasi GPS.";
    render();
    return;
  }
  state.gpsLoading = true;
  state.gpsError = "";
  render();
  navigator.geolocation.getCurrentPosition(
    (pos) => {
      state.gpsLoading = false;
      state.gps = {
        latitude: pos.coords.latitude,
        longitude: pos.coords.longitude,
        accuracy: Math.round(pos.coords.accuracy || 0),
      };
      render();
    },
    (err) => {
      state.gpsLoading = false;
      state.gpsError =
        err.code === 1
          ? "Izin lokasi ditolak. Aktifkan izin lokasi di browser agar bisa absen."
          : "Gagal mendapatkan titik GPS. Pastikan GPS aktif dan coba lagi.";
      render();
    },
    { enableHighAccuracy: true, timeout: 15000, maximumAge: 5000 }
  );
}

function navigate(page) {
  state.page = page;
  state.drawerOpen = false;
  if (page === "attendance" && !state.gps && !state.gpsLoading) {
    requestGpsLocation();
  }
  render();
  window.scrollTo({ top: 0, behavior: "smooth" });
}

function startBannerAutoSlide() {
  clearInterval(bannerTimer);
  bannerTimer = setInterval(() => {
    if (!state.token || state.page !== "home") return;
    state.bannerIndex = (state.bannerIndex + 1) % state.banners.length;
    const track = document.getElementById("banner-track");
    if (track) track.style.transform = `translateX(-${state.bannerIndex * 100}%)`;
    document.querySelectorAll(".banner-dot").forEach((dot, idx) => {
      dot.classList.toggle("active", idx === state.bannerIndex);
    });
  }, 4500);
}

function renderLogin() {
  const lastId = localStorage.getItem(STORAGE_KEYS.LAST_ID) || "";
  return `
    <div class="login-hero">
      <div class="login-logo"><img src="/icon.svg" alt="Logo" /></div>
      <h1>BLUD SPAM Nagekeo</h1>
      <p>Tirta Nagekeo Berseri • Versi Web Langsung Pakai</p>
    </div>

    <div class="login-card">
      <h2>Masuk ke Akun</h2>
      <p class="muted">Gunakan ID Pegawai dan PIN terdaftar tanpa perlu instal aplikasi.</p>
      <div id="login-error" class="alert alert-danger hidden"></div>
      <form id="login-form">
        <div class="field">
          <label for="staff-id">ID Pegawai / Username</label>
          <input id="staff-id" class="input" type="text" value="${esc(lastId)}" placeholder="Contoh: STAF01" required />
        </div>
        <div class="field">
          <label for="staff-pin">PIN / Password</label>
          <div class="input-wrap">
            <input id="staff-pin" class="input has-toggle" type="password" inputmode="numeric" placeholder="Minimal 6 digit" required />
            <button type="button" id="toggle-pin" class="toggle-pin">Lihat</button>
          </div>
        </div>
        <button id="login-submit" type="submit" class="btn btn-primary">Masuk Sekarang</button>
      </form>
    </div>

    <div class="content">
      <div class="card">
        <div class="card-title" style="margin-bottom: 6px;">Tips Akses Cepat di HP</div>
        <p class="muted">Buka menu browser (⋮ atau Bagikan) lalu pilih <strong>Tambahkan ke Layar Utama</strong> agar langsung terbuka seperti aplikasi tanpa unduh APK.</p>
      </div>
    </div>
  `;
}

function renderTopBar() {
  const initials = (state.staff?.name || "S")
    .split(" ")
    .slice(0, 2)
    .map((p) => p[0] || "")
    .join("")
    .toUpperCase();
  const safeAvatar = safeImageDataUrl(state.profilePhotoDataUrl);
  const avatarContent = safeAvatar
    ? `<img src="${safeAvatar}" alt="Profil" />`
    : esc(initials);

  return `
    <header class="topbar">
      <div class="topbar-left">
        <button class="menu-btn" id="open-drawer" aria-label="Buka menu">
          <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round">
            <line x1="4" y1="6" x2="20" y2="6" />
            <line x1="4" y1="12" x2="20" y2="12" />
            <line x1="4" y1="18" x2="20" y2="18" />
          </svg>
        </button>
        <button class="avatar-btn" data-nav="profile" aria-label="Profil pegawai">${avatarContent}</button>
        <div class="user-meta">
          <div class="name">${esc(state.staff?.name || "-")}</div>
          <div class="sub">${esc(state.staff?.id || "")} • ${esc(state.staff?.unit || "-")}</div>
        </div>
      </div>
      <button class="icon-btn" id="refresh-all" aria-label="Muat ulang data" title="Muat ulang">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
          <polyline points="23 4 23 10 17 10"></polyline>
          <path d="M20.49 15a9 9 0 1 1-2.12-9.36L23 10"></path>
        </svg>
      </button>
    </header>
  `;
}

function renderDrawer() {
  const navItems = [
    { id: "home", label: "🏠 Beranda" },
    { id: "attendance", label: "📍 Absensi (3 Sesi)" },
    { id: "tasks", label: "📋 Tugas Lapangan" },
    { id: "performance", label: "📈 Nilai Kinerja" },
    { id: "history", label: "🕒 Riwayat Absensi" },
    { id: "profile", label: "👤 Profil & Banner" },
  ];
  return `
    <div id="drawer-backdrop" class="drawer-backdrop ${state.drawerOpen ? "" : "hidden"}"></div>
    <aside class="drawer ${state.drawerOpen ? "open" : ""}" aria-label="Menu navigasi">
      <div class="drawer-head">
        <div style="font-weight:700; font-size:1.05rem;">${esc(state.staff?.name || "")}</div>
        <div style="font-size:0.82rem; opacity:0.88; margin-top:2px;">${esc(state.staff?.unit || "-")} • ${esc(state.staff?.role || "STAF")}</div>
      </div>
      <div class="drawer-nav">
        ${navItems
          .map(
            (n) =>
              `<button class="drawer-item ${state.page === n.id ? "active" : ""}" data-nav="${n.id}">${n.label}</button>`
          )
          .join("")}
        <hr style="border:none; border-top:1px solid var(--border); margin:8px 0;" />
        <button class="drawer-item danger" id="btn-logout">🚪 Keluar Akun</button>
      </div>
    </aside>
  `;
}

function renderHome() {
  const today = new Date();
  const todayLogs = state.attendance.filter((r) => isSameDay(r.time, today));
  const doneSessions = new Set(todayLogs.map((r) => r.session).filter(Boolean));
  const doneCount = SESSIONS.filter((s) => doneSessions.has(s.label)).length;

  const perf = state.performance;
  const openTasks = state.tasks.filter(
    (t) => t.status !== "Terverifikasi" && t.status !== "Selesai"
  ).length;

  return `
    <div class="banner-box">
      <div id="banner-track" class="banner-track" style="transform: translateX(-${state.bannerIndex * 100}%)">
        ${state.banners
          .map((b) => {
            const safeImg = safeImageDataUrl(b.image);
            const bgStyle = safeImg
              ? `background-image: url('${safeImg}')`
              : `background: ${b.bg}`;
            return `
              <div class="banner-slide" style="${bgStyle}">
                <div class="banner-slide-content">
                  <h3>${esc(b.title)}</h3>
                  <p>${esc(b.subtitle)}</p>
                </div>
              </div>
            `;
          })
          .join("")}
      </div>
      <div class="banner-dots">
        ${state.banners
          .map(
            (_, idx) =>
              `<button class="banner-dot ${idx === state.bannerIndex ? "active" : ""}" data-slide="${idx}" aria-label="Slide ${idx + 1}"></button>`
          )
          .join("")}
      </div>
    </div>

    <div class="quick-grid">
      <button class="quick-tile" data-absen-type="office">
        <div class="quick-icon" style="background:#e6f2f8; color:#0b5d8a;">🏢</div>
        <span class="quick-label">Absen Kantor</span>
      </button>
      <button class="quick-tile" data-absen-type="field">
        <div class="quick-icon" style="background:#e7f6ee; color:#156d3f;">📍</div>
        <span class="quick-label">Absen Lapangan</span>
      </button>
      <button class="quick-tile" data-nav="tasks">
        <div class="quick-icon" style="background:#fff5e5; color:#995800;">📋</div>
        <span class="quick-label">Tugas (${openTasks})</span>
      </button>
      <button class="quick-tile" data-nav="performance">
        <div class="quick-icon" style="background:#eef2ff; color:#3730a3;">📈</div>
        <span class="quick-label">Kinerja</span>
      </button>
      <button class="quick-tile" data-nav="history">
        <div class="quick-icon" style="background:#f3e8ff; color:#6b21a8;">🕒</div>
        <span class="quick-label">Riwayat</span>
      </button>
      <button class="quick-tile" data-nav="profile">
        <div class="quick-icon" style="background:#fce7f3; color:#9d174d;">🖼️</div>
        <span class="quick-label">Profil &amp; Slide</span>
      </button>
    </div>

    <section class="card">
      <div class="card-header">
        <div>
          <div class="card-title">Presensi Hari Ini</div>
          <div class="muted">${formatDateOnly(today)}</div>
        </div>
        <span class="badge ${doneCount > 0 ? "badge-ok" : "badge-info"}">${doneCount}/3 Sesi</span>
      </div>
      <div class="session-strip">
        ${SESSIONS.map((s) => {
          const done = doneSessions.has(s.label);
          return `
            <div class="session-pill ${done ? "done" : ""}">
              <div class="s-name">${esc(s.label.split(" ")[0])} ${esc(s.label.split(" ")[1])}</div>
              <div class="s-time">${done ? "✓ Tercatat" : esc(s.timeRange.replace(" WITA", ""))}</div>
            </div>
          `;
        }).join("")}
      </div>
    </section>

    <section class="card">
      <div class="card-header">
        <div>
          <div class="card-title">Kinerja Bulan ${esc(state.perfPeriod)}</div>
          <div class="muted">Rekap sementara dari server</div>
        </div>
        <button class="btn btn-secondary btn-sm" data-nav="performance">Detail</button>
      </div>
      ${
        perf && perf.hasRowData
          ? `
            <div class="row-between">
              <div>
                <div style="font-size:1.6rem; font-weight:800; color:var(--primary);">${perf.score.toFixed(1)}</div>
                <div class="muted">Hadir ${perf.presentDays}/${perf.workingDays} hari kerja</div>
              </div>
              <span class="badge ${perf.salaryDelayed ? "badge-bad" : "badge-ok"}">${esc(perf.category)}</span>
            </div>
          `
          : `<p class="muted">Belum ada data penilaian bulan ini. Buka menu Kinerja untuk melihat detail.</p>`
      }
    </section>

    <section class="card">
      <div class="card-header">
        <div class="card-title">Aktivitas Terbaru</div>
        <button class="btn btn-secondary btn-sm" data-nav="history">Semua</button>
      </div>
      ${
        state.attendance.length
          ? state.attendance
              .slice(0, 3)
              .map(renderAttendanceRow)
              .join("")
          : `<p class="muted">Belum ada riwayat presensi tercatat.</p>`
      }
    </section>
  `;
}

function renderAttendanceRow(r) {
  const statusBadge = r.locationStatus
    ? `<span class="badge ${r.locationStatus === "Di Lokasi" ? "badge-ok" : "badge-warn"}">${esc(r.locationStatus)}</span>`
    : `<span class="badge badge-info">${r.type === "office" ? "Kantor" : "Lapangan"}</span>`;
  return `
    <div class="list-item">
      <div class="row-between">
        <strong>${r.type === "office" ? "Absen di Kantor" : "Absen Lapangan"}</strong>
        ${statusBadge}
      </div>
      <div class="muted" style="margin-top:4px;">
        ${formatDateTime(r.time)}${r.session ? ` • ${esc(r.session)}` : ""}
      </div>
      ${
        r.photoLinks?.length
          ? `<div style="margin-top:6px;">${r.photoLinks
              .map((url, i) => {
                const safe = safeHttpsUrl(url);
                return safe
                  ? `<a href="${esc(safe)}" target="_blank" rel="noopener noreferrer" style="font-size:0.8rem; color:var(--primary); margin-right:10px;">Foto ${i + 1} ↗</a>`
                  : "";
              })
              .join("")}</div>`
          : ""
      }
    </div>
  `;
}

function renderAttendancePage() {
  const cfg = state.officeConfig;
  let distText = "Menunggu koordinat GPS...";
  let withinOffice = false;
  if (state.gps && cfg.latitude != null && cfg.longitude != null) {
    const d = distanceMeters(
      state.gps.latitude,
      state.gps.longitude,
      cfg.latitude,
      cfg.longitude
    );
    withinOffice = d <= cfg.radiusMeters;
    distText = `Jarak dari kantor: <strong>${Math.round(d)} m</strong> (batas ${Math.round(cfg.radiusMeters)} m) • Akurasi ±${state.gps.accuracy} m`;
  }

  return `
    <section class="card">
      <div class="card-title" style="margin-bottom:10px;">1. Jenis Absensi</div>
      <div class="seg-row">
        <button class="seg-btn ${state.selectedType === "office" ? "active" : ""}" data-select-type="office">🏢 Absen Kantor</button>
        <button class="seg-btn ${state.selectedType === "field" ? "active" : ""}" data-select-type="field">📍 Absen Lapangan</button>
      </div>
    </section>

    <section class="card">
      <div class="card-title" style="margin-bottom:10px;">2. Pilih Sesi (3 Sesi Harian)</div>
      ${SESSIONS.map(
        (s) => `
          <div class="session-option ${state.selectedSession === s.id ? "active" : ""}" data-select-session="${s.id}">
            <div>
              <div style="font-weight:700; font-size:0.92rem;">${esc(s.label)}</div>
              <div class="muted">${esc(s.timeRange)}</div>
            </div>
            <span>${state.selectedSession === s.id ? "🔵" : "⚪"}</span>
          </div>
        `
      ).join("")}
    </section>

    <section class="card">
      <div class="card-header">
        <div class="card-title">3. Lokasi GPS</div>
        <button class="btn btn-secondary btn-sm" id="btn-refresh-gps">${state.gpsLoading ? "Mencari..." : "Perbarui GPS"}</button>
      </div>
      ${
        state.gpsError
          ? `<div class="alert alert-danger">${esc(state.gpsError)}</div>`
          : state.gps
          ? `
            <div class="alert ${state.selectedType === "office" && !withinOffice ? "alert-warn" : "alert-ok"}">
              <div>${distText}</div>
              <div style="font-size:0.78rem; margin-top:4px; opacity:0.85;">
                Titik Anda: ${state.gps.latitude.toFixed(6)}, ${state.gps.longitude.toFixed(6)}
              </div>
            </div>
          `
          : `<div class="alert alert-info">Mengambil lokasi GPS perangkat...</div>`
      }
      <div class="muted" style="font-size:0.78rem;">
        Kantor: ${cfg.latitude.toFixed(6)}, ${cfg.longitude.toFixed(6)} (radius ${Math.round(cfg.radiusMeters)} m)
      </div>
    </section>

    <section class="card">
      <div class="card-header">
        <div>
          <div class="card-title">4. Foto Dokumentasi (Maks. 2 Foto)</div>
          <div class="muted">${state.selectedType === "field" ? "Wajib minimal 1 foto untuk absen lapangan" : "Opsional (maksimal 2 foto)"}</div>
        </div>
        <span class="badge badge-info">${state.pendingPhotos.length}/2</span>
      </div>
      <div class="seg-row">
        <label class="btn btn-secondary" style="cursor:pointer;">
          📷 Kamera
          <input id="input-camera" type="file" accept="image/*" capture="environment" class="hidden" ${state.pendingPhotos.length >= 2 ? "disabled" : ""} />
        </label>
        <label class="btn btn-outline" style="cursor:pointer;">
          🖼️ Galeri
          <input id="input-gallery" type="file" accept="image/*" multiple class="hidden" ${state.pendingPhotos.length >= 2 ? "disabled" : ""} />
        </label>
      </div>
      ${
        state.pendingPhotos.length
          ? `
            <div class="photo-grid">
              ${state.pendingPhotos
                .map(
                  (p, i) => `
                    <div class="photo-thumb">
                      <img src="${p.dataUrl}" alt="Lampiran ${i + 1}" />
                      <button class="photo-remove" data-remove-photo="${i}" aria-label="Hapus foto">✕</button>
                    </div>
                  `
                )
                .join("")}
            </div>
          `
          : ""
      }
    </section>

    <button id="btn-submit-absen" class="btn btn-primary" ${state.submitting ? "disabled" : ""}>
      ${state.submitting ? "Mengirim Presensi..." : "Kirim Presensi Sekarang"}
    </button>
  `;
}

function renderTasksPage() {
  const leader = isLeader();
  return `
    ${
      leader
        ? `
          <section class="card">
            <div class="card-title" style="margin-bottom:10px;">Buat Tugas Baru</div>
            <form id="create-task-form">
              <div class="field">
                <label for="task-assignee">Penerima Tugas</label>
                <select id="task-assignee" class="select" required>
                  <option value="">-- Pilih Staf --</option>
                  ${state.assignees
                    .map(
                      (s) =>
                        `<option value="${esc(s.id)}">${esc(s.name)} (${esc(s.id)})</option>`
                    )
                    .join("")}
                </select>
              </div>
              <div class="field">
                <label for="task-title">Judul Tugas</label>
                <input id="task-title" class="input" type="text" required placeholder="Contoh: Cek pipa distribusi unit utara" />
              </div>
              <div class="field">
                <label for="task-desc">Uraian Tugas</label>
                <textarea id="task-desc" class="textarea" placeholder="Detail pekerjaan..."></textarea>
              </div>
              <div class="field">
                <label for="task-due">Tenggat (Opsional)</label>
                <input id="task-due" class="input" type="date" />
              </div>
              <button type="submit" class="btn btn-primary">Kirim Tugas</button>
            </form>
          </section>
        `
        : ""
    }

    <section class="card">
      <div class="card-header">
        <div class="card-title">Daftar Tugas (${state.tasks.length})</div>
        <button class="btn btn-secondary btn-sm" id="btn-reload-tasks">Muat Ulang</button>
      </div>
      ${
        state.tasks.length
          ? state.tasks
              .map((t) => {
                const st = t.status || "Belum";
                const badgeCls =
                  st === "Terverifikasi" || st === "Selesai"
                    ? "badge-ok"
                    : st === "Dilaksanakan" || st === "Proses" || st === "Diterima"
                    ? "badge-warn"
                    : "badge-info";
                let actionBtn = "";
                if (st === "Diberikan" || st === "Belum") {
                  actionBtn = `<button class="btn btn-secondary btn-sm" data-accept-task="${esc(t.id)}">Terima / Kerjakan</button>`;
                } else if (st === "Diterima" || st === "Proses") {
                  actionBtn = `<button class="btn btn-primary btn-sm" data-complete-task="${esc(t.id)}">Laporkan Selesai</button>`;
                } else if (st === "Dilaksanakan" && leader) {
                  actionBtn = `<button class="btn btn-primary btn-sm" data-verify-task="${esc(t.id)}">Verifikasi</button>`;
                }
                return `
                  <div class="list-item">
                    <div class="row-between">
                      <strong>${esc(t.title)}</strong>
                      <span class="badge ${badgeCls}">${esc(st)}</span>
                    </div>
                    <div class="muted" style="margin-top:4px;">
                      Staf: ${esc(t.staffName || t.staffId)}${t.dueAt ? ` • Tenggat: ${formatDateOnly(t.dueAt)}` : ""}
                    </div>
                    ${t.description ? `<p style="font-size:0.86rem; margin-top:6px;">${esc(t.description)}</p>` : ""}
                    ${t.report ? `<div class="alert alert-ok" style="margin-top:8px; margin-bottom:0;">Laporan: ${esc(t.report)}</div>` : ""}
                    ${actionBtn ? `<div style="margin-top:10px;">${actionBtn}</div>` : ""}
                  </div>
                `;
              })
              .join("")
          : `<p class="muted">Belum ada tugas yang tercatat.</p>`
      }
    </section>
  `;
}

function renderPerformancePage() {
  const p = state.performance;
  const bar = (label, pct, weight) => `
    <div class="bar-row">
      <div class="bar-head">
        <span>${label} (bobot ${weight}%)</span>
        <strong>${Number(pct || 0).toFixed(1)}%</strong>
      </div>
      <div class="bar-track"><div class="bar-fill" style="width:${Math.min(100, Math.max(0, Number(pct || 0)))}%"></div></div>
    </div>
  `;

  return `
    <section class="card">
      <div class="row-between">
        <div>
          <div class="card-title">Periode Penilaian</div>
          <div class="muted">Pilih bulan (YYYY-MM)</div>
        </div>
        <input id="perf-month" type="month" class="input" style="width:auto;" value="${esc(state.perfPeriod)}" />
      </div>
    </section>

    ${
      !p || !p.hasRowData
        ? `<section class="card"><p class="muted">Data penilaian untuk periode ${esc(state.perfPeriod)} belum tersedia.</p></section>`
        : `
          ${
            p.salaryDelayed
              ? `<div class="alert alert-danger"><strong>Peringatan:</strong> Kategori kinerja <strong>${esc(p.category)}</strong> — tercatat penundaan penerimaan gaji sampai pembinaan/evaluasi selesai.</div>`
              : ""
          }
          <section class="card">
            <div class="row-between">
              <div>
                <div class="muted">Nilai Akhir</div>
                <div style="font-size:2rem; font-weight:800; color:var(--primary);">${p.score.toFixed(1)}</div>
              </div>
              <div style="text-align:right;">
                <span class="badge ${p.salaryDelayed ? "badge-bad" : "badge-ok"}">${esc(p.category)}</span>
                <div class="muted" style="margin-top:6px;">${p.isFinal ? "Final" : "Sementara"}</div>
              </div>
            </div>
            <div class="muted" style="margin-top:10px;">
              Hadir ${p.presentDays} dari ${p.workingDays} hari kerja (Alpa: ${p.absentDays})
            </div>
            ${p.description ? `<p style="font-size:0.86rem; margin-top:8px;">${esc(p.description)}</p>` : ""}
          </section>

          <section class="card">
            <div class="card-title" style="margin-bottom:12px;">Rincian Komponen</div>
            ${bar("Kehadiran", p.attendancePct, p.weights.hadir)}
            ${bar("Ketepatan Waktu", p.onTimePct, p.weights.tepat)}
            ${bar("Lokasi Kantor", p.locationPct, p.weights.lokasi)}
            ${bar("Absen Pulang", p.checkoutPct, p.weights.pulang)}
            ${bar("Penyelesaian Tugas", p.tasksPct, p.weights.tugas)}
          </section>
        `
    }
  `;
}

function renderHistoryPage() {
  return `
    <section class="card">
      <div class="card-header">
        <div class="card-title">Riwayat Presensi (${state.attendance.length})</div>
        <button class="btn btn-secondary btn-sm" id="btn-reload-history">Muat Ulang</button>
      </div>
      ${
        state.attendance.length
          ? state.attendance.map(renderAttendanceRow).join("")
          : `<p class="muted">Belum ada riwayat absensi.</p>`
      }
    </section>
  `;
}

function renderProfilePage() {
  const initials = (state.staff?.name || "S")
    .split(" ")
    .slice(0, 2)
    .map((p) => p[0] || "")
    .join("")
    .toUpperCase();

  return `
    <section class="card" style="text-align:center;">
      <div class="profile-avatar-lg">
        ${safeImageDataUrl(state.profilePhotoDataUrl) ? `<img src="${safeImageDataUrl(state.profilePhotoDataUrl)}" alt="Foto Profil" />` : esc(initials)}
      </div>
      <h3>${esc(state.staff?.name || "-")}</h3>
      <p class="muted">${esc(state.staff?.id || "")} • ${esc(state.staff?.unit || "-")} (${esc(state.staff?.role || "STAF")})</p>
      <div class="seg-row" style="margin-top:14px;">
        <label class="btn btn-secondary" style="cursor:pointer;">
          Ganti Foto Profil
          <input id="input-profile-photo" type="file" accept="image/*" class="hidden" />
        </label>
        <button class="btn btn-outline" id="btn-reset-profile-photo">Reset Foto</button>
      </div>
    </section>

    <section class="card">
      <div class="card-title" style="margin-bottom:6px;">Kelola 5 Gambar Banner Slide</div>
      <p class="muted" style="margin-bottom:12px;">Gambar disimpan lokal di browser perangkat Anda untuk menghiasi beranda.</p>
      ${state.banners
        .map(
          (b, idx) => `
            <div class="list-item">
              <div class="row-between">
                <div>
                  <strong>Slide ${idx + 1}: ${esc(b.title)}</strong>
                  <div class="muted">${b.image ? "Gambar khusus terpasang" : "Tema bawaan"}</div>
                </div>
                <div style="display:flex; gap:6px;">
                  <label class="btn btn-secondary btn-sm" style="cursor:pointer;">
                    Pilih
                    <input type="file" accept="image/*" class="hidden banner-file-input" data-banner-idx="${idx}" />
                  </label>
                  ${
                    b.image
                      ? `<button class="btn btn-outline btn-sm" data-reset-banner="${idx}">Reset</button>`
                      : ""
                  }
                </div>
              </div>
            </div>
          `
        )
        .join("")}
    </section>

    <button class="btn btn-danger" id="btn-logout-profile">Keluar dari Akun</button>
  `;
}

function render() {
  const root = document.getElementById("app");
  if (!state.token || !state.staff) {
    root.innerHTML = `<div class="app-shell">${renderLogin()}</div>`;
    bindLoginEvents();
    return;
  }

  let pageHtml = "";
  if (state.page === "home") pageHtml = renderHome();
  else if (state.page === "attendance") pageHtml = renderAttendancePage();
  else if (state.page === "tasks") pageHtml = renderTasksPage();
  else if (state.page === "performance") pageHtml = renderPerformancePage();
  else if (state.page === "history") pageHtml = renderHistoryPage();
  else if (state.page === "profile") pageHtml = renderProfilePage();

  root.innerHTML = `
    <div class="app-shell">
      ${renderTopBar()}
      ${renderDrawer()}
      <main class="content">${pageHtml}</main>
    </div>
  `;
  bindMainEvents();
}

function bindLoginEvents() {
  const form = document.getElementById("login-form");
  const pinInput = document.getElementById("staff-pin");
  const toggleBtn = document.getElementById("toggle-pin");
  const errBox = document.getElementById("login-error");
  const submitBtn = document.getElementById("login-submit");

  toggleBtn?.addEventListener("click", () => {
    const isHidden = pinInput.type === "password";
    pinInput.type = isHidden ? "text" : "password";
    toggleBtn.textContent = isHidden ? "Tutup" : "Lihat";
  });

  form?.addEventListener("submit", async (e) => {
    e.preventDefault();
    const now = Date.now();
    if (loginLockUntil > now) {
      const waitSec = Math.ceil((loginLockUntil - now) / 1000);
      errBox.textContent = `Terlalu banyak percobaan gagal. Tunggu ${waitSec} detik lagi.`;
      errBox.classList.remove("hidden");
      return;
    }
    const id = document.getElementById("staff-id").value.trim();
    const pin = pinInput.value.trim();
    errBox.classList.add("hidden");
    submitBtn.disabled = true;
    submitBtn.textContent = "Memeriksa...";
    try {
      const session = await api.login(id, pin);
      loginFailCount = 0;
      loginLockUntil = 0;
      state.token = session.token;
      state.staff = session.staff;
      state.officeConfig = session.officeConfig;
      state.profilePhotoDataUrl = localStorage.getItem(
        STORAGE_KEYS.PROFILE_PHOTO + session.staff.id
      );
      localStorage.setItem(STORAGE_KEYS.LAST_ID, session.staff.id);
      localStorage.setItem(STORAGE_KEYS.SESSION, JSON.stringify(session));
      state.page = "home";
      render();
      refreshAllData();
      startBannerAutoSlide();
    } catch (err) {
      loginFailCount += 1;
      if (loginFailCount >= 5) {
        loginLockUntil = Date.now() + 30000;
        errBox.textContent = "Terlalu banyak percobaan masuk gagal. Tunggu 30 detik sebelum mencoba lagi.";
      } else {
        errBox.textContent = err.message || "Gagal masuk.";
      }
      errBox.classList.remove("hidden");
      submitBtn.disabled = false;
      submitBtn.textContent = "Masuk Sekarang";
    }
  });
}

function bindMainEvents() {
  document.getElementById("open-drawer")?.addEventListener("click", () => {
    state.drawerOpen = true;
    render();
  });
  document.getElementById("drawer-backdrop")?.addEventListener("click", () => {
    state.drawerOpen = false;
    render();
  });
  document.getElementById("refresh-all")?.addEventListener("click", async () => {
    showToast("Memperbarui data...");
    await refreshAllData();
  });

  document.querySelectorAll("[data-nav]").forEach((el) => {
    el.addEventListener("click", () => navigate(el.dataset.nav));
  });

  document.querySelectorAll("[data-absen-type]").forEach((el) => {
    el.addEventListener("click", () => {
      state.selectedType = el.dataset.absenType;
      navigate("attendance");
    });
  });

  document.querySelectorAll("[data-slide]").forEach((el) => {
    el.addEventListener("click", () => {
      state.bannerIndex = Number(el.dataset.slide);
      render();
    });
  });

  const logoutFn = () => {
    const t = state.token;
    state.token = "";
    state.staff = null;
    state.attendance = [];
    state.tasks = [];
    state.performance = null;
    state.drawerOpen = false;
    localStorage.removeItem(STORAGE_KEYS.SESSION);
    if (t) {
      postAppsScript({ action: "logout", token: t }).catch(() => {});
    }
    render();
  };
  document.getElementById("btn-logout")?.addEventListener("click", logoutFn);
  document.getElementById("btn-logout-profile")?.addEventListener("click", logoutFn);

  // Attendance events
  document.querySelectorAll("[data-select-type]").forEach((el) => {
    el.addEventListener("click", () => {
      state.selectedType = el.dataset.selectType;
      render();
    });
  });
  document.querySelectorAll("[data-select-session]").forEach((el) => {
    el.addEventListener("click", () => {
      state.selectedSession = el.dataset.selectSession;
      render();
    });
  });
  document.getElementById("btn-refresh-gps")?.addEventListener("click", requestGpsLocation);

  const handlePhotoFiles = async (fileList) => {
    const files = Array.from(fileList || []);
    for (const file of files) {
      if (state.pendingPhotos.length >= 2) {
        showToast("Maksimal 2 foto per absensi.");
        break;
      }
      try {
        const compressed = await compressImageFile(file);
        state.pendingPhotos.push(compressed);
      } catch (e) {
        showToast(e.message);
      }
    }
    render();
  };
  document
    .getElementById("input-camera")
    ?.addEventListener("change", (e) => handlePhotoFiles(e.target.files));
  document
    .getElementById("input-gallery")
    ?.addEventListener("change", (e) => handlePhotoFiles(e.target.files));
  document.querySelectorAll("[data-remove-photo]").forEach((el) => {
    el.addEventListener("click", () => {
      state.pendingPhotos.splice(Number(el.dataset.removePhoto), 1);
      render();
    });
  });

  document.getElementById("btn-submit-absen")?.addEventListener("click", async () => {
    if (!state.gps) {
      showToast("Lokasi GPS belum tersedia. Klik Perbarui GPS.");
      return;
    }
    if (state.selectedType === "field" && state.pendingPhotos.length < 1) {
      showToast("Absen lapangan wajib melampirkan minimal 1 foto (maks. 2 foto).");
      return;
    }
    const session = SESSIONS.find((s) => s.id === state.selectedSession) || SESSIONS[0];
    state.submitting = true;
    render();
    try {
      await api.saveAttendance({
        type: state.selectedType,
        session,
        latitude: state.gps.latitude,
        longitude: state.gps.longitude,
        accuracy: state.gps.accuracy,
        photos: state.pendingPhotos,
      });
      state.pendingPhotos = [];
      showToast("Presensi berhasil disimpan ke Google Sheets!");
      await refreshAllData();
      navigate("home");
    } catch (err) {
      showToast(err.message || "Gagal menyimpan presensi.");
    } finally {
      state.submitting = false;
      render();
    }
  });

  // Tasks events
  document.getElementById("btn-reload-tasks")?.addEventListener("click", refreshAllData);
  document.getElementById("btn-reload-history")?.addEventListener("click", refreshAllData);

  document.getElementById("create-task-form")?.addEventListener("submit", async (e) => {
    e.preventDefault();
    const staffId = document.getElementById("task-assignee").value;
    const title = document.getElementById("task-title").value.trim();
    const description = document.getElementById("task-desc").value.trim();
    const dueYmd = document.getElementById("task-due").value;
    try {
      await api.createTask({ staffId, title, description, dueYmd });
      showToast("Tugas berhasil dikirim.");
      await refreshAllData();
    } catch (err) {
      showToast(err.message);
    }
  });

  document.querySelectorAll("[data-accept-task]").forEach((el) => {
    el.addEventListener("click", async () => {
      try {
        await api.acceptTask(el.dataset.acceptTask);
        showToast("Status tugas diperbarui.");
        await refreshAllData();
      } catch (err) {
        showToast(err.message);
      }
    });
  });

  document.querySelectorAll("[data-complete-task]").forEach((el) => {
    el.addEventListener("click", async () => {
      const report = window.prompt("Masukkan laporan pelaksanaan tugas:");
      if (!report || !report.trim()) return;
      try {
        await api.completeTask(el.dataset.completeTask, report.trim());
        showToast("Laporan tugas tersimpan.");
        await refreshAllData();
      } catch (err) {
        showToast(err.message);
      }
    });
  });

  document.querySelectorAll("[data-verify-task]").forEach((el) => {
    el.addEventListener("click", async () => {
      const note = window.prompt("Catatan verifikasi (opsional):", "") ?? "";
      try {
        await api.verifyTask(el.dataset.verifyTask, note.trim());
        showToast("Tugas diverifikasi.");
        await refreshAllData();
      } catch (err) {
        showToast(err.message);
      }
    });
  });

  // Performance month change
  document.getElementById("perf-month")?.addEventListener("change", async (e) => {
    if (!e.target.value) return;
    state.perfPeriod = e.target.value;
    try {
      state.performance = await api.getPerformance(state.perfPeriod);
    } catch (err) {
      showToast(err.message);
      state.performance = null;
    }
    render();
  });

  // Profile photo & banners
  document
    .getElementById("input-profile-photo")
    ?.addEventListener("change", async (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      try {
        const compressed = await compressImageFile(file, 640, 0.8);
        state.profilePhotoDataUrl = compressed.dataUrl;
        localStorage.setItem(
          STORAGE_KEYS.PROFILE_PHOTO + state.staff.id,
          compressed.dataUrl
        );
        postAppsScript({
          action: "updateProfilePhoto",
          token: state.token,
          name: compressed.fileName,
          mimeType: "image/jpeg",
          base64: compressed.base64,
        }).catch(() => {});
        showToast("Foto profil diperbarui.");
        render();
      } catch (err) {
        showToast(err.message);
      }
    });

  document
    .getElementById("btn-reset-profile-photo")
    ?.addEventListener("click", () => {
      state.profilePhotoDataUrl = null;
      localStorage.removeItem(STORAGE_KEYS.PROFILE_PHOTO + state.staff.id);
      showToast("Foto profil dikembalikan ke awal.");
      render();
    });

  document.querySelectorAll(".banner-file-input").forEach((input) => {
    input.addEventListener("change", async (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      const idx = Number(input.dataset.bannerIdx);
      try {
        const compressed = await compressImageFile(file, 1024, 0.72);
        state.banners[idx].image = compressed.dataUrl;
        saveBanners();
        showToast(`Gambar banner Slide ${idx + 1} diperbarui.`);
        render();
      } catch (err) {
        showToast(err.message);
      }
    });
  });

  document.querySelectorAll("[data-reset-banner]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const idx = Number(btn.dataset.resetBanner);
      state.banners[idx].image = null;
      saveBanners();
      showToast(`Slide ${idx + 1} dikembalikan ke default.`);
      render();
    });
  });
}

(function bootstrap() {
  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEYS.SESSION) || "null");
    if (saved?.token && saved?.staff) {
      state.token = saved.token;
      state.staff = saved.staff;
      state.officeConfig = saved.officeConfig || { ...DEFAULT_OFFICE };
      state.profilePhotoDataUrl = localStorage.getItem(
        STORAGE_KEYS.PROFILE_PHOTO + saved.staff.id
      );
      render();
      refreshAllData();
      startBannerAutoSlide();
      return;
    }
  } catch (_) {}
  render();
})();
