import axios from "axios";
import reviewerAxiosInstance from "./reviewerAxiosInstance";

const publicApi = axios.create({ baseURL: import.meta.env.VITE_API_URL });
const ownFeedbackPath = "/reviewer/feedback/me";

export async function getReviewerFeedback(page, signal) {
  const response = await publicApi.get("/public/reviewer-feedback", {
    params: { page },
    signal,
  });
  return response.data;
}

export async function getMyReviewerFeedback(signal) {
  const response = await reviewerAxiosInstance.get(ownFeedbackPath, {
    signal,
    skipSessionRedirect: true,
  });
  return response.status === 204 ? null : response.data;
}

export async function saveMyReviewerFeedback(content) {
  const response = await reviewerAxiosInstance.put(ownFeedbackPath, { content }, {
    skipSessionRedirect: true,
  });
  return response.data;
}
