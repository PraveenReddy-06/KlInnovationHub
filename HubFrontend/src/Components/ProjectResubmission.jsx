import { useState } from "react";
import toast from "react-hot-toast";
import authenticatedAxiosInstance from "../Api/AuthenticatedAxiosInstance";

export default function ProjectResubmission({ project, isGroup = false, onResubmitted }) {
  const [editing, setEditing] = useState(false);
  const [saving, setSaving] = useState(false);
  const [form, setForm] = useState(() => ({
    projectName: project.projectName || project.project_name || "",
    ...Object.fromEntries(["description", "githubUrl", "liveUrl", "choice", "tech1", "tech2", "tech3"].map(key => [key, project[key] || ""])),
  }));
  if (project.status !== "RESUBMIT") return null;

  const submit = async (event) => {
    event.preventDefault();
    setSaving(true);
    try {
      await authenticatedAxiosInstance.post(
        `/${isGroup ? "groupProject" : "project"}/${isGroup ? project.groupProjectId : project.projectId}/resubmit`, form,
      );
      toast.success("Project resubmitted to the same reviewer");
      setEditing(false);
      await onResubmitted();
    } catch (error) {
      toast.error(error.response?.data?.message || "Unable to resubmit. Refresh and try again.");
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="mt-4 text-white">
      <p className="text-sm font-semibold text-amber-300">Changes requested</p>
      <p className="mt-2 whitespace-pre-wrap text-sm text-slate-200">{project.revisionFeedback}</p>
      {project.changesRequestedAt && <p className="mt-2 text-xs text-slate-400">Requested {new Date(project.changesRequestedAt).toLocaleString()}</p>}
      {!editing ? (
        <button onClick={() => setEditing(true)} className="mt-4 rounded-lg bg-cyan-400 px-4 py-2 font-semibold text-black">Edit and Resubmit</button>
      ) : (
        <form onSubmit={submit} className="mt-4 space-y-3">
          {[["projectName", "Project name"], ["description", "Description"], ["githubUrl", "GitHub URL"], ["liveUrl", "Live URL (optional)"], ["choice", "Domain"], ["tech1", "Technology 1"], ["tech2", "Technology 2"], ["tech3", "Technology 3"]].map(([key, label]) => (
            <label key={key} className="block text-sm">
              {label}
              {key === "description" ? (
                <textarea required rows={5} value={form[key]} onChange={e => setForm({ ...form, [key]: e.target.value })} className="mt-1 w-full rounded-lg border border-white/20 bg-slate-900 p-2" />
              ) : (
                <input required={["projectName", "githubUrl", "choice"].includes(key)} maxLength={key === "githubUrl" ? 100 : 255} type={key === "liveUrl" ? "url" : "text"} value={form[key]} onChange={e => setForm({ ...form, [key]: e.target.value })} className="mt-1 w-full rounded-lg border border-white/20 bg-slate-900 p-2" />
              )}
            </label>
          ))}
          <p className="text-xs text-slate-300">Your updated project will return to the same reviewer. {isGroup && "Team membership stays unchanged."}</p>
          <div className="flex gap-3">
            <button disabled={saving} type="submit" className="rounded-lg bg-cyan-400 px-4 py-2 text-black disabled:opacity-50">{saving ? "Submitting…" : "Resubmit Project"}</button>
            <button disabled={saving} type="button" onClick={() => setEditing(false)}>Cancel</button>
          </div>
        </form>
      )}
    </div>
  );
}
