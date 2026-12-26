import { useEffect, useState } from "react";
import { Quote } from "lucide-react";
import {
  getMyReviewerFeedback,
  getReviewerFeedback,
  saveMyReviewerFeedback,
} from "../Api/reviewerFeedbackApi";

const MAX_LENGTH = 500;

function feedbackError(error, fallback) {
  const status = error.response?.status;
  return status === 401 || status === 403 ? "Sign in as a reviewer to share feedback." : fallback;
}

function ReviewerFeedbackForm({ onSaved }) {
  const [entry, setEntry] = useState(undefined);
  const [content, setContent] = useState("");
  const [loadError, setLoadError] = useState("");
  const [saving, setSaving] = useState(false);
  const [notice, setNotice] = useState(null);

  useEffect(() => {
    const controller = new AbortController();
    getMyReviewerFeedback(controller.signal)
      .then((feedback) => {
        setEntry(feedback);
        setContent(feedback?.content ?? "");
      })
      .catch((error) => {
        if (!controller.signal.aborted) {
          setLoadError(feedbackError(error, "Your feedback could not be loaded. Refresh to try again."));
        }
      });

    return () => controller.abort();
  }, []);

  async function submitFeedback(event) {
    event.preventDefault();
    const trimmedContent = content.trim();
    if (saving || !trimmedContent || trimmedContent === entry?.content) return;

    setSaving(true);
    setNotice(null);
    try {
      const saved = await saveMyReviewerFeedback(trimmedContent);
      setEntry(saved);
      setContent(saved.content);
      setNotice({ message: entry ? "Your feedback was updated." : "Your feedback was posted." });
      onSaved();
    } catch (error) {
      setNotice({
        error: true,
        message: feedbackError(error, "Your feedback could not be saved. Please try again."),
      });
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="mt-6 max-w-2xl rounded-2xl border border-accent/20 bg-secondary p-5 sm:p-6">
      <h3 className="text-lg font-semibold text-vanilla-custard">Share your experience</h3>
      {loadError ? (
        <p className="mt-3 text-sm text-cream" role="alert">{loadError}</p>
      ) : entry === undefined ? (
        <p className="mt-3 text-sm text-misty-sage" role="status">Loading your feedback…</p>
      ) : (
        <form className="mt-4 space-y-3" onSubmit={submitFeedback}>
          <label htmlFor="reviewer-feedback" className="block text-sm text-cream">
            What’s working well, and what could we improve?
          </label>
          <p id="reviewer-feedback-public" className="text-sm text-misty-sage">
            Your feedback will appear on this public page with your name and designation.
          </p>
          <textarea
            id="reviewer-feedback"
            aria-describedby="reviewer-feedback-public reviewer-feedback-length"
            rows={4}
            maxLength={MAX_LENGTH}
            required
            disabled={saving}
            value={content}
            onChange={(event) => {
              setContent(event.target.value);
              setNotice(null);
            }}
            className="w-full rounded-xl border border-accent/30 bg-primary/70 p-3 text-cream focus-visible:outline-2 focus-visible:outline-sky"
          />
          <div className="flex flex-wrap items-center justify-between gap-3">
            <button
              type="submit"
              disabled={saving || !content.trim() || content.trim() === entry?.content}
              className="rounded-lg bg-tan px-4 py-2 text-sm font-semibold text-primary hover:bg-vanilla-custard disabled:opacity-50"
            >
              {saving ? "Saving…" : entry ? "Update feedback" : "Post feedback"}
            </button>
            <p id="reviewer-feedback-length" className="text-xs text-misty-sage">
              {content.length} / {MAX_LENGTH}
            </p>
          </div>
          {notice && (
            <p role={notice.error ? "alert" : "status"} className="text-sm text-cream">
              {notice.message}
            </p>
          )}
        </form>
      )}
    </div>
  );
}

export default function ReviewerFeedback({ isReviewer }) {
  const [request, setRequest] = useState({ page: 0 });
  const [result, setResult] = useState(null);
  const { page } = request;

  useEffect(() => {
    const controller = new AbortController();
    getReviewerFeedback(request.page, controller.signal)
      .then((data) => setResult({ request, data }))
      .catch(() => {
        if (!controller.signal.aborted) setResult({ request, failed: true });
      });

    return () => controller.abort();
  }, [request]);

  const isLoading = result?.request !== request;
  const { items, hasNext } = result?.data ?? {};

  return (
    <section aria-labelledby="reviewer-perspectives" className="border-b border-accent/20 bg-primary">
      <div className="mx-auto max-w-7xl px-6 py-12 sm:py-14">
        <h2 id="reviewer-perspectives" className="text-3xl font-bold text-vanilla-custard md:text-4xl">
          Reviewer Perspectives
        </h2>
        {isReviewer && <ReviewerFeedbackForm onSaved={() => setRequest({ page: 0 })} />}
        <div className="mt-6">
          {isLoading ? (
            <p className="text-sm text-misty-sage" role="status">Loading reviewer feedback…</p>
          ) : result.failed ? (
            <div className="text-sm text-cream">
              <p role="alert">Reviewer feedback is temporarily unavailable.</p>
              <button type="button" className="mt-2 text-sky underline" onClick={() => setRequest({ page })}>
                Try again
              </button>
            </div>
          ) : (
            <>
              {items.length === 0 ? (
                <p className="text-sm text-misty-sage">
                  {page === 0 ? "No reviewer feedback has been posted yet." : "There’s no feedback on this page."}
                </p>
              ) : (
                <ul className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
                  {items.map(({ id, reviewerName, reviewerDesignation, content }) => (
                    <li key={id} className="min-w-0">
                      <figure className="flex h-full flex-col overflow-hidden rounded-2xl border border-sky/25 bg-linear-to-br from-secondary to-dashboard shadow-lg shadow-black/15">
                        <div className="flex-1 border-t-2 border-tan/70 px-5 py-5 sm:px-6">
                          <Quote aria-hidden="true" size={24} className="mb-3 text-tan" />
                          <blockquote className="whitespace-pre-wrap [overflow-wrap:anywhere] text-base leading-relaxed text-cream">
                            {content}
                          </blockquote>
                        </div>
                        <figcaption className="mx-5 border-t border-sky/25 pb-5 pt-4 [overflow-wrap:anywhere] sm:mx-6 md:min-h-22">
                          <p className="font-semibold text-vanilla-custard">{reviewerName}</p>
                          {reviewerDesignation?.trim() && (
                            <p className="mt-1 text-sm text-light-blue">{reviewerDesignation}</p>
                          )}
                        </figcaption>
                      </figure>
                    </li>
                  ))}
                </ul>
              )}
              {(page > 0 || hasNext) && (
                <div className="mt-5 flex flex-wrap items-center gap-4 text-sm text-cream">
                  {page > 0 && (
                    <button type="button" className="text-sky underline" onClick={() => setRequest({ page: page - 1 })}>
                      Previous feedback
                    </button>
                  )}
                  {hasNext && (
                    <button type="button" className="text-sky underline" onClick={() => setRequest({ page: page + 1 })}>
                      Next feedback
                    </button>
                  )}
                </div>
              )}
            </>
          )}
        </div>
      </div>
    </section>
  );
}
