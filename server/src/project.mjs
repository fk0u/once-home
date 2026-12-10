// Public facts about the open-source project for the website: stars, contributors, issue reporters and how steadily
// it is developed (commits per week over the last year). Read from the public GitHub API, cached by the caller.
// GITHUB_TOKEN (optional, read-only) raises GitHub's rate limit; nothing else needs it.

const API = "https://api.github.com";
const isBot = (u) => !u || u.type === "Bot" || /\[bot\]$|bot(app)?$/i.test(u.login || "");

async function gh(path, token) {
  const r = await fetch(API + path, {
    headers: { Accept: "application/vnd.github+json", "User-Agent": "ONCE-ControlPlane", ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    signal: AbortSignal.timeout(20_000),
  });
  if (!r.ok) throw new Error(`GitHub ${r.status} ${path}`);
  return r.json();
}

async function pages(path, token, max) {
  const out = [];
  for (let p = 1; p <= max; p++) {
    const list = await gh(`${path}${path.includes("?") ? "&" : "?"}per_page=100&page=${p}`, token);
    out.push(...list);
    if (list.length < 100) break;
  }
  return out;
}

/** GitHub's weekly commit totals (52 weeks, oldest first). GitHub answers 202 while it computes them; then null. */
async function commitWeeks(repo, token) {
  const r = await fetch(`${API}/repos/${repo}/stats/commit_activity`, {
    headers: { Accept: "application/vnd.github+json", "User-Agent": "ONCE-ControlPlane", ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    signal: AbortSignal.timeout(20_000),
  });
  if (r.status !== 200) return null;
  const list = await r.json();
  if (!Array.isArray(list) || !list.length) return null;
  return list.map((w) => ({ week: new Date(w.week * 1000).toISOString().slice(0, 10), commits: w.total || 0 }));
}

/** Everything the site shows. Each part is fetched on its own: one failing part is null, not a failed page.
 *  `prev` (the last good result) fills the parts that failed this time. */
export async function fetchProject(repo, token = process.env.GITHUB_TOKEN || "", prev = null) {
  const [info, contributors, weeks, issues, closed, merged] = await Promise.allSettled([
    gh(`/repos/${repo}`, token),
    pages(`/repos/${repo}/contributors`, token, 2),
    commitWeeks(repo, token),
    pages(`/repos/${repo}/issues?state=all`, token, 3), // includes pull requests; split below
    gh(`/search/issues?q=repo:${repo}+type:issue+state:closed&per_page=1`, token),
    gh(`/search/issues?q=repo:${repo}+type:pr+is:merged&per_page=1`, token),
  ]).then((rs) => rs.map((r) => (r.status === "fulfilled" ? r.value : null)));
  if (!info && !prev) throw new Error("GitHub unavailable");
  let reporters = prev?.reporters || [];
  if (issues) {
    const m = new Map();
    for (const it of issues) {
      if (it.pull_request || isBot(it.user)) continue;
      const r = m.get(it.user.login) || { login: it.user.login, avatar: it.user.avatar_url, issues: 0 };
      r.issues++; m.set(it.user.login, r);
    }
    reporters = [...m.values()].sort((a, b) => b.issues - a.issues).slice(0, 60);
  }
  const w = weeks || prev?.weeks || null;
  return {
    repo,
    url: `https://github.com/${repo}`,
    stars: info ? info.stargazers_count || 0 : prev?.stars ?? 0,
    forks: info ? info.forks_count || 0 : prev?.forks ?? 0,
    watchers: info ? info.subscribers_count || 0 : prev?.watchers ?? 0,
    open_issues: info && issues ? Math.max(0, (info.open_issues_count || 0) - issues.filter((i) => i.pull_request && i.state === "open").length) : prev?.open_issues ?? 0,
    closed_issues: closed ? closed.total_count || 0 : prev?.closed_issues ?? 0,
    merged_prs: merged ? merged.total_count || 0 : prev?.merged_prs ?? 0,
    created_at: info?.created_at || prev?.created_at || "",
    pushed_at: info?.pushed_at || prev?.pushed_at || "",
    license: info?.license?.spdx_id || prev?.license || "",
    weeks: w, // null until GitHub has computed them
    commits_year: w ? w.reduce((a, x) => a + x.commits, 0) : null,
    active_weeks: w ? w.filter((x) => x.commits > 0).length : null, // of 52: how steady development is
    // weeks since the first commit (at most 52): active_weeks out of this is the honest "how steady" number
    weeks_since_start: (() => { const c = Date.parse(info?.created_at || prev?.created_at || ""); return c ? Math.min(52, Math.max(1, Math.ceil((Date.now() - c) / (7 * 86_400_000)))) : 52; })(),
    contributors: contributors ? contributors.filter((u) => !isBot(u)).map((u) => ({ login: u.login, avatar: u.avatar_url, contributions: u.contributions })) : prev?.contributors || [],
    reporters,
  };
}
