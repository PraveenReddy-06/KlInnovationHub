import { useEffect, useMemo, useState } from "react";
import { Clock3, Loader2, RefreshCw, Search } from "lucide-react";
import adminAxiosInstance from "../../../Api/adminAxiosInstance";

const PAGE_SIZE = 10;

const formatDate = (value) => {
  if (!value) return "—";
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? "Date unavailable"
    : date.toLocaleString("en-IN", { dateStyle: "medium", timeStyle: "short" });
};

const isWaitingForStudent = (project) => project.status === "RESUBMIT";

const ProjectResubmissions = () => {
  const [projects, setProjects] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(false);
  const [refreshKey, setRefreshKey] = useState(0);
  const [search, setSearch] = useState("");
  const [stage, setStage] = useState("ALL");
  const [page, setPage] = useState(1);

  useEffect(() => {
    const controller = new AbortController();
    adminAxiosInstance.get("/admin/projects/resubmissions", { signal: controller.signal })
      .then(({ data }) => {
        if (!Array.isArray(data)) throw new Error("Unexpected resubmission data");
        if (!controller.signal.aborted) setProjects(data);
      })
      .catch(() => {
        if (!controller.signal.aborted) setError(true);
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [refreshKey]);

  const refresh = () => {
    setLoading(true);
    setError(false);
    setPage(1);
    setRefreshKey((key) => key + 1);
  };

  const waitingCount = projects.filter(isWaitingForStudent).length;
  const filtered = useMemo(() => {
    const query = search.trim().toLowerCase();
    return projects.filter((project) => {
      if (stage === "RESUBMIT" && !isWaitingForStudent(project)) return false;
      if (stage === "PENDING_REVIEW" && isWaitingForStudent(project)) return false;
      return !query || [
        project.projectName, project.projectId, project.type,
        project.studentName, project.studentId, project.studentEmail,
        project.reviewerName, project.reviewerId, project.reviewerEmail,
      ].some((value) => String(value ?? "").toLowerCase().includes(query));
    });
  }, [projects, search, stage]);

  const pageCount = Math.ceil(filtered.length / PAGE_SIZE);
  const currentPage = Math.min(page, Math.max(pageCount, 1));
  const visible = filtered.slice((currentPage - 1) * PAGE_SIZE, currentPage * PAGE_SIZE);

  return (
    <section id="project-resubmissions" aria-labelledby="resubmission-heading" className="mt-12 scroll-mt-24">
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 mb-5">
        <div>
          <div className="flex items-center gap-2">
            <Clock3 size={21} />
            <h2 id="resubmission-heading" className="text-xl sm:text-2xl font-bold">Project Resubmissions</h2>
          </div>
          <p className="mt-1 text-sm text-gray-300">Track active solo and group project revisions.</p>
        </div>
        <button type="button" onClick={refresh} disabled={loading}
          className="self-start sm:self-auto flex items-center gap-2 rounded-xl border border-black/20 bg-white/70 px-4 py-2.5 text-sm font-semibold text-black hover:bg-white disabled:opacity-50">
          <RefreshCw size={17} className={loading ? "animate-spin" : ""} />
          Refresh resubmissions
        </button>
      </div>

      {loading ? (
        <div role="status" className="rounded-2xl border border-black/10 bg-cream p-10 flex items-center justify-center gap-3 text-gray-700">
          <Loader2 size={20} className="animate-spin" /> Loading project resubmissions...
        </div>
      ) : error ? (
        <div role="alert" className="rounded-2xl border border-red-200 bg-cream p-6 text-gray-800">
          Unable to load project resubmissions. Use Refresh resubmissions to try again.
        </div>
      ) : (
        <>
          <div className="grid sm:grid-cols-2 gap-3 mb-4">
            <Summary count={waitingCount} label="Awaiting student changes" color="text-amber-800" />
            <Summary count={projects.length - waitingCount} label="Resubmitted — awaiting reviewer" color="text-sky-800" />
          </div>
          <div className="flex flex-col sm:flex-row gap-3 mb-5">
            <div className="relative flex-1">
              <Search size={18} className="absolute left-3 top-1/2 -translate-y-1/2 text-gray-500" />
              <input type="search" aria-label="Search resubmissions" value={search}
                onChange={(event) => { setSearch(event.target.value); setPage(1); }}
                placeholder="Search project, student or reviewer..."
                className="w-full rounded-xl border border-black/20 bg-white/90 pl-10 pr-4 py-3 text-sm text-black focus:bg-white" />
            </div>
            <select aria-label="Resubmission stage" value={stage}
              onChange={(event) => { setStage(event.target.value); setPage(1); }}
              className="rounded-xl border border-black/20 bg-white/90 px-4 py-3 text-sm text-black">
              <option value="ALL">All stages</option>
              <option value="RESUBMIT">Awaiting student changes</option>
              <option value="PENDING_REVIEW">Resubmitted — awaiting reviewer</option>
            </select>
          </div>

          {filtered.length === 0 ? (
            <div className="rounded-2xl border border-black/10 bg-cream p-10 text-center text-primary">
              <p className="font-bold">{projects.length ? "No matching resubmissions" : "No active resubmissions"}</p>
              <p className="mt-1 text-sm text-gray-600">
                {projects.length ? "Try another search or stage." : "Projects with requested changes will appear here."}
              </p>
            </div>
          ) : (
            <>
              <div className="space-y-4">
                {visible.map((project) => <RevisionCard key={project.type + "-" + project.projectId} project={project} />)}
              </div>
              <div className="mt-4 flex flex-wrap items-center justify-between gap-3">
                <p className="text-sm text-gray-200">
                  Showing {(currentPage - 1) * PAGE_SIZE + 1}–{Math.min(currentPage * PAGE_SIZE, filtered.length)} of {filtered.length}
                </p>
                {pageCount > 1 && (
                  <div className="flex items-center gap-2 text-sm">
                    <button type="button" onClick={() => setPage(currentPage - 1)} disabled={currentPage === 1}
                      className="rounded-lg bg-cream px-3 py-2 font-semibold text-primary disabled:opacity-50">Previous</button>
                    <span>Page {currentPage} of {pageCount}</span>
                    <button type="button" onClick={() => setPage(currentPage + 1)} disabled={currentPage === pageCount}
                      className="rounded-lg bg-cream px-3 py-2 font-semibold text-primary disabled:opacity-50">Next</button>
                  </div>
                )}
              </div>
            </>
          )}
        </>
      )}
    </section>
  );
};

const Summary = ({ count, label, color }) => (
  <div className="rounded-xl bg-cream border border-black/10 px-5 py-4">
    <p className="text-sm text-gray-700">{label}</p>
    <p className={"mt-1 text-2xl font-bold " + color}>{count}</p>
  </div>
);

const RevisionCard = ({ project }) => {
  const waiting = isWaitingForStudent(project);
  const groupProject = project.type === "GROUP";
  return (
    <article className="rounded-2xl border border-black/10 bg-cream p-5 sm:p-6 text-primary shadow-sm">
      <div className="flex flex-col sm:flex-row sm:items-start sm:justify-between gap-3 border-b border-black/10 pb-4">
        <div className="min-w-0">
          <p className="text-xs font-semibold text-gray-500">{groupProject ? "Group" : "Solo"} project #{project.projectId}</p>
          <h3 className="mt-1 text-lg font-bold break-words">{project.projectName || "Untitled project"}</h3>
        </div>
        <span className={"self-start shrink-0 rounded-full border px-3 py-1 text-xs font-semibold " + (
          waiting ? "bg-amber-100 border-amber-300 text-amber-800" : "bg-sky-100 border-sky-300 text-sky-800"
        )}>
          {waiting ? "Awaiting student changes" : "Resubmitted — awaiting reviewer"}
        </span>
      </div>
      <div className="mt-4 grid sm:grid-cols-2 lg:grid-cols-3 gap-3">
        <div className="min-w-0 rounded-xl border border-black/10 bg-white/50 p-4">
          <p className="text-xs uppercase tracking-wider font-semibold text-gray-500">{groupProject ? "Student / Team lead" : "Student"}</p>
          <p className="mt-2 font-semibold break-words">{project.studentName || "Name unavailable"}</p>
          <p className="text-xs text-gray-600">ID: {project.studentId ?? "Unavailable"}</p>
          <p className="text-xs text-gray-600 break-all">{project.studentEmail || "Email unavailable"}</p>
        </div>
        <div className="min-w-0 rounded-xl border border-black/10 bg-white/50 p-4">
          <p className="text-xs uppercase tracking-wider font-semibold text-gray-500">Assigned reviewer</p>
          <p className="mt-2 font-semibold break-words">{project.reviewerName || "Name unavailable"}</p>
          <p className="text-xs text-gray-600">ID: {project.reviewerId ?? "Unavailable"}</p>
          <p className="text-xs text-gray-600 break-all">{project.reviewerEmail || "Email unavailable"}</p>
          <p className="mt-1 text-xs text-gray-600 break-words">
            {[project.reviewerDesignation, project.reviewerDepartment].filter(Boolean).join(" · ")}
          </p>
        </div>
        <div className="rounded-xl border border-black/10 bg-white/50 p-4">
          <p className="text-xs uppercase tracking-wider font-semibold text-gray-500">Changes requested</p>
          <p className="mt-1 text-sm font-semibold">{formatDate(project.changesRequestedAt)}</p>
          <p className="mt-3 text-xs uppercase tracking-wider font-semibold text-gray-500">
            {waiting ? "Previous resubmission" : "Resubmitted"}
          </p>
          <p className="mt-1 text-sm font-semibold">{project.resubmittedAt ? formatDate(project.resubmittedAt) : "Not yet resubmitted"}</p>
        </div>
      </div>
      {project.revisionFeedback && (
        <details className="mt-4 rounded-xl border border-black/10 bg-white/50 p-4">
          <summary className="cursor-pointer text-sm font-semibold">Reviewer feedback</summary>
          <p className="mt-2 whitespace-pre-wrap break-words text-sm leading-6 text-gray-700">{project.revisionFeedback}</p>
        </details>
      )}
    </article>
  );
};

export default ProjectResubmissions;
