import { useState, useRef, useEffect } from "react";
import { useParams } from "react-router-dom";
import { Send, FileText, Bot, User, Loader2, ChevronDown } from "lucide-react";
import { getChatHistory } from "../services/api";
import toast from "react-hot-toast";
import clsx from "clsx";

/**
 * ChatPage — the main Q&A interface for a selected document.
 *
 * Connects to the backend SSE endpoint (POST /api/chat/ask) and streams
 * GPT-4o responses token-by-token into the UI.
 */
export default function ChatPage() {
  const { docId } = useParams();
  const [messages, setMessages] = useState([]);
  const [input, setInput] = useState("");
  const [isStreaming, setIsStreaming] = useState(false);
  const [docName, setDocName] = useState("");
  const messagesEndRef = useRef(null);
  const abortRef = useRef(null);

  // Load chat history on mount
  useEffect(() => {
    loadHistory();
  }, [docId]);

  // Auto-scroll to bottom when messages update
  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [messages]);

  async function loadHistory() {
    try {
      const history = await getChatHistory(docId);
      const formatted = history.flatMap((h) => [
        { role: "user", content: h.question, id: `u-${h.id}` },
        { role: "assistant", content: h.answer, id: `a-${h.id}` },
      ]);
      setMessages(formatted);
    } catch {
      // new document — no history yet
    }
  }

  async function handleSend() {
    if (!input.trim() || isStreaming) return;

    const question = input.trim();
    setInput("");

    // Add user message immediately
    const userMsg = { role: "user", content: question, id: Date.now() + "-u" };
    const assistantMsg = { role: "assistant", content: "", id: Date.now() + "-a", streaming: true };
    setMessages((prev) => [...prev, userMsg, assistantMsg]);
    setIsStreaming(true);

    try {
      const token = localStorage.getItem("jwt");

      // Use fetch with streaming — EventSource doesn't support POST + body
      const response = await fetch(`${import.meta.env.VITE_API_URL}/api/chat/ask`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({ question, docId }),
      });

      if (!response.ok) throw new Error("Request failed: " + response.status);

      const reader = response.body.getReader();
      const decoder = new TextDecoder();
      abortRef.current = reader;
      let buffer = "";

      while (true) {
        const { done, value } = await reader.read();
        if (done) break;

        buffer += decoder.decode(value, { stream: true });
        const lines = buffer.split("\n");
        buffer = lines.pop(); // incomplete line stays in buffer

        for (const line of lines) {
          if (line.startsWith("data:")) {
            const data = line.slice(5).trim();
            if (data === "[DONE]") {
              setMessages((prev) =>
                prev.map((m) =>
                  m.id === assistantMsg.id ? { ...m, streaming: false } : m
                )
              );
              setIsStreaming(false);
              return;
            }
            if (line.startsWith("event: token")) continue;
            // Append token to assistant message
            setMessages((prev) =>
              prev.map((m) =>
                m.id === assistantMsg.id
                  ? { ...m, content: m.content + data }
                  : m
              )
            );
          }
        }
      }
    } catch (err) {
      toast.error("Something went wrong. Please try again.");
      setMessages((prev) => prev.filter((m) => m.id !== assistantMsg.id));
    } finally {
      setIsStreaming(false);
    }
  }

  function handleKeyDown(e) {
    if (e.key === "Enter" && !e.shiftKey) {
      e.preventDefault();
      handleSend();
    }
  }

  return (
    <div className="flex flex-col h-screen bg-gray-950 text-gray-100">

      {/* Header */}
      <div className="flex items-center gap-3 px-6 py-4 border-b border-gray-800 bg-gray-900">
        <div className="flex items-center justify-center w-9 h-9 rounded-lg bg-blue-600">
          <FileText size={18} />
        </div>
        <div>
          <p className="text-sm font-semibold text-white">{docName || docId}</p>
          <p className="text-xs text-gray-400">Powered by GPT-4o · RAG Pipeline</p>
        </div>
      </div>

      {/* Messages */}
      <div className="flex-1 overflow-y-auto px-4 py-6 space-y-6">
        {messages.length === 0 && (
          <div className="flex flex-col items-center justify-center h-full gap-4 text-gray-500">
            <Bot size={48} strokeWidth={1} />
            <p className="text-lg font-medium">Ask anything about your document</p>
            <p className="text-sm">I'll search through the document and give you accurate answers.</p>
          </div>
        )}

        {messages.map((msg) => (
          <div
            key={msg.id}
            className={clsx("flex gap-3 max-w-3xl mx-auto", {
              "flex-row-reverse": msg.role === "user",
            })}
          >
            {/* Avatar */}
            <div
              className={clsx(
                "flex-shrink-0 flex items-center justify-center w-8 h-8 rounded-full text-sm",
                msg.role === "user"
                  ? "bg-blue-600 text-white"
                  : "bg-gray-700 text-gray-300"
              )}
            >
              {msg.role === "user" ? <User size={15} /> : <Bot size={15} />}
            </div>

            {/* Bubble */}
            <div
              className={clsx("rounded-2xl px-4 py-3 max-w-[80%] text-sm leading-relaxed", {
                "bg-blue-600 text-white rounded-tr-sm": msg.role === "user",
                "bg-gray-800 text-gray-100 rounded-tl-sm": msg.role === "assistant",
              })}
            >
              {msg.content || (msg.streaming && (
                <span className="flex items-center gap-1 text-gray-400">
                  <Loader2 size={14} className="animate-spin" /> Thinking…
                </span>
              ))}
              {msg.streaming && msg.content && (
                <span className="inline-block w-1.5 h-4 ml-0.5 bg-blue-400 animate-pulse rounded" />
              )}
            </div>
          </div>
        ))}
        <div ref={messagesEndRef} />
      </div>

      {/* Input */}
      <div className="px-4 py-4 border-t border-gray-800 bg-gray-900">
        <div className="max-w-3xl mx-auto flex gap-3 items-end">
          <textarea
            value={input}
            onChange={(e) => setInput(e.target.value)}
            onKeyDown={handleKeyDown}
            placeholder="Ask a question about your document…"
            rows={1}
            disabled={isStreaming}
            className="flex-1 resize-none bg-gray-800 border border-gray-700 rounded-xl px-4 py-3
                       text-sm text-gray-100 placeholder-gray-500 focus:outline-none focus:border-blue-500
                       disabled:opacity-50 transition-colors"
            style={{ minHeight: "48px", maxHeight: "160px" }}
          />
          <button
            onClick={handleSend}
            disabled={isStreaming || !input.trim()}
            className="flex items-center justify-center w-12 h-12 rounded-xl bg-blue-600
                       hover:bg-blue-500 disabled:opacity-40 disabled:cursor-not-allowed
                       transition-colors flex-shrink-0"
          >
            {isStreaming ? (
              <Loader2 size={18} className="animate-spin" />
            ) : (
              <Send size={18} />
            )}
          </button>
        </div>
        <p className="text-center text-xs text-gray-600 mt-2">
          Enter to send · Shift+Enter for new line
        </p>
      </div>
    </div>
  );
}
