import { useState, useCallback } from "react";
import { useNavigate } from "react-router-dom";
import { useDropzone } from "react-dropzone";
import { Upload, FileText, CheckCircle2, AlertCircle, Loader2, Brain } from "lucide-react";
import { uploadDocument, listDocuments } from "../services/api";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import toast from "react-hot-toast";
import clsx from "clsx";

export default function UploadPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [uploading, setUploading] = useState(false);

  const { data: documents = [], isLoading } = useQuery({
    queryKey: ["documents"],
    queryFn: listDocuments,
  });

  const onDrop = useCallback(async (acceptedFiles) => {
    const file = acceptedFiles[0];
    if (!file) return;

    setUploading(true);
    const toastId = toast.loading(`Uploading ${file.name}…`);

    try {
      const doc = await uploadDocument(file);
      toast.success(`"${file.name}" uploaded successfully!`, { id: toastId });
      queryClient.invalidateQueries(["documents"]);
      // Navigate to chat for this document
      navigate(`/chat/${doc.docId}`);
    } catch (err) {
      toast.error("Upload failed. Please try again.", { id: toastId });
    } finally {
      setUploading(false);
    }
  }, [navigate, queryClient]);

  const { getRootProps, getInputProps, isDragActive } = useDropzone({
    onDrop,
    accept: { "application/pdf": [".pdf"], "application/vnd.openxmlformats-officedocument.wordprocessingml.document": [".docx"] },
    maxFiles: 1,
    disabled: uploading,
  });

  function statusIcon(status) {
    if (status === "COMPLETED") return <CheckCircle2 size={16} className="text-green-400" />;
    if (status === "FAILED") return <AlertCircle size={16} className="text-red-400" />;
    return <Loader2 size={16} className="text-yellow-400 animate-spin" />;
  }

  return (
    <div className="min-h-screen bg-gray-950 text-gray-100">

      {/* Header */}
      <div className="border-b border-gray-800 bg-gray-900 px-6 py-5">
        <div className="max-w-4xl mx-auto flex items-center gap-3">
          <div className="flex items-center justify-center w-10 h-10 rounded-xl bg-blue-600">
            <Brain size={20} />
          </div>
          <div>
            <h1 className="text-lg font-bold text-white">AI Document Assistant</h1>
            <p className="text-xs text-gray-400">Upload a document · Ask questions · Get AI-powered answers</p>
          </div>
        </div>
      </div>

      <div className="max-w-4xl mx-auto px-6 py-10 space-y-10">

        {/* Drop zone */}
        <div>
          <h2 className="text-sm font-semibold text-gray-400 uppercase tracking-widest mb-4">
            Upload Document
          </h2>
          <div
            {...getRootProps()}
            className={clsx(
              "border-2 border-dashed rounded-2xl p-14 text-center cursor-pointer transition-all",
              isDragActive
                ? "border-blue-500 bg-blue-500/10"
                : "border-gray-700 hover:border-gray-500 hover:bg-gray-900/50",
              uploading && "opacity-50 cursor-not-allowed"
            )}
          >
            <input {...getInputProps()} />
            <div className="flex flex-col items-center gap-4">
              {uploading ? (
                <Loader2 size={40} className="text-blue-400 animate-spin" />
              ) : (
                <Upload size={40} className={isDragActive ? "text-blue-400" : "text-gray-500"} />
              )}
              <div>
                <p className="text-base font-medium text-gray-200">
                  {uploading
                    ? "Uploading and processing…"
                    : isDragActive
                    ? "Drop it here!"
                    : "Drag & drop a PDF or DOCX"}
                </p>
                <p className="text-sm text-gray-500 mt-1">or click to browse · max 50 MB</p>
              </div>
            </div>
          </div>
        </div>

        {/* Pipeline steps */}
        <div className="grid grid-cols-3 gap-4">
          {[
            { step: "01", title: "Upload", desc: "PDF or DOCX gets parsed and chunked" },
            { step: "02", title: "Embed", desc: "Each chunk is embedded via OpenAI ada-002" },
            { step: "03", title: "Ask", desc: "Your question retrieves relevant context → GPT-4o answers" },
          ].map((s) => (
            <div key={s.step} className="bg-gray-900 border border-gray-800 rounded-xl p-5">
              <span className="text-xs font-mono text-blue-500">{s.step}</span>
              <p className="text-sm font-semibold text-white mt-1">{s.title}</p>
              <p className="text-xs text-gray-400 mt-1">{s.desc}</p>
            </div>
          ))}
        </div>

        {/* Documents list */}
        {documents.length > 0 && (
          <div>
            <h2 className="text-sm font-semibold text-gray-400 uppercase tracking-widest mb-4">
              Your Documents
            </h2>
            <div className="space-y-2">
              {documents.map((doc) => (
                <div
                  key={doc.docId}
                  onClick={() => doc.status === "COMPLETED" && navigate(`/chat/${doc.docId}`)}
                  className={clsx(
                    "flex items-center gap-4 bg-gray-900 border border-gray-800 rounded-xl px-5 py-4 transition-colors",
                    doc.status === "COMPLETED"
                      ? "cursor-pointer hover:border-blue-600 hover:bg-gray-800"
                      : "cursor-default opacity-60"
                  )}
                >
                  <FileText size={20} className="text-blue-400 flex-shrink-0" />
                  <div className="flex-1 min-w-0">
                    <p className="text-sm font-medium text-white truncate">{doc.fileName}</p>
                    <p className="text-xs text-gray-500">
                      {doc.chunkCount ? `${doc.chunkCount} chunks` : "Processing…"} ·{" "}
                      {(doc.fileSize / 1024).toFixed(1)} KB
                    </p>
                  </div>
                  {statusIcon(doc.status)}
                </div>
              ))}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
