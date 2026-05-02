import axios from "axios";

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || "http://localhost:8080",
});

// Attach JWT to every request
api.interceptors.request.use((config) => {
  const token = localStorage.getItem("jwt");
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

// Redirect to login on 401
api.interceptors.response.use(
  (res) => res,
  (err) => {
    if (err.response?.status === 401) {
      localStorage.removeItem("jwt");
      window.location.href = "/login";
    }
    return Promise.reject(err);
  }
);

// ── Auth ──────────────────────────────────────────────────────────────
export const login = (email, password) =>
  api.post("/api/auth/login", { email, password }).then((r) => r.data);

export const register = (email, password, name) =>
  api.post("/api/auth/register", { email, password, name }).then((r) => r.data);

// ── Documents ─────────────────────────────────────────────────────────
export const uploadDocument = (file) => {
  const form = new FormData();
  form.append("file", file);
  return api.post("/api/documents/upload", form).then((r) => r.data);
};

export const listDocuments = () =>
  api.get("/api/documents").then((r) => r.data);

export const deleteDocument = (docId) =>
  api.delete(`/api/documents/${docId}`);

// ── Chat ──────────────────────────────────────────────────────────────
export const getChatHistory = (docId) =>
  api.get(`/api/chat/history/${docId}`).then((r) => r.data);
