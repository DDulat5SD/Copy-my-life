// Community Posts (community.html): everyone's public posts in one feed, sorted Latest, Popular
// or Following, with likes, comments, bookmarks and reports from posts.js (its feed mode). The
// sidebar shows only real data: the most liked and discussed posts and the top routines. Text
// from other members is written with textContent, never as HTML.
(function () {
  const token = localStorage.getItem("token");

  if (!token) {
    window.location.href = "login.html";
    return;
  }

  const SORTS = ["latest", "popular", "following"];
  const NOTES = {
    latest: "The newest public posts first.",
    popular: "Most likes and comments first.",
    following: "Public posts by members you follow, newest first."
  };

  const $ = (id) => document.getElementById(id);

  function element(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text != null) node.textContent = text;
    return node;
  }

  // ?sort=popular keeps the chosen order across a refresh or a shared link.
  const asked = new URLSearchParams(window.location.search).get("sort");
  let sort = SORTS.includes(asked) ? asked : "latest";

  const feed = CopyMyLifePosts.mount($("communityFeed"), {token, feed: sort, idPrefix: "feed-"});

  function showSort() {
    document.querySelectorAll(".cp-filter").forEach((button) => {
      button.setAttribute("aria-pressed", String(button.dataset.sort === sort));
    });
    $("filterNote").textContent = NOTES[sort];
  }

  document.querySelector(".cp-filters").addEventListener("click", (event) => {
    const button = event.target.closest(".cp-filter");
    if (!button) return;
    sort = button.dataset.sort;
    const url = new URL(window.location.href);
    if (sort === "latest") url.searchParams.delete("sort");
    else url.searchParams.set("sort", sort);
    history.replaceState(null, "", url);
    showSort();
    // Choosing the same filter again reloads it.
    feed.sort(sort);
  });

  showSort();

  // ---- sidebar ----

  async function get(url) {
    const response = await fetch(url, {headers: {"Authorization": "Bearer " + token}, cache: "no-store"});
    if (!response.ok) throw new Error("Not available");
    return response.json();
  }

  function count(value, one, many) {
    const number = Number(value) || 0;
    return number + " " + (number === 1 ? one : many);
  }

  function status(id, text) {
    $(id).textContent = text || "";
    $(id).hidden = !text;
  }

  // The popular feed's first posts, as long as someone liked or commented on them.
  async function loadHighlights() {
    try {
      const data = await get("/posts/feed?sort=popular&page=0&size=3");
      const engaged = data.posts.filter((post) => (Number(post.likeCount) || 0) + (Number(post.commentCount) || 0) > 0);
      $("highlights").replaceChildren(...engaged.map((post) => {
        const item = element("li", "cp-rank__item");
        const link = element("a", "cp-rank__link");
        link.href = post.ownedByMe ? "profile.html#posts" : "user-profile.html?id=" + encodeURIComponent(post.authorId);
        const snippet = post.text ? post.text.replace(/\s+/g, " ").trim() : "A photo post";
        link.append(element("span", "cp-rank__title", snippet.length > 90 ? snippet.slice(0, 90).trimEnd() + "…" : snippet),
            element("span", "cp-rank__meta", (post.authorName || "User") + " · "
                + count(post.likeCount, "like", "likes") + " · " + count(post.commentCount, "comment", "comments")));
        item.append(link);
        return item;
      }));
      status("highlightsStatus", engaged.length ? "" : "No likes or comments yet. Start a conversation on a post below.");
    } catch (error) {
      $("highlights").replaceChildren();
      status("highlightsStatus", "Highlights could not be loaded right now.");
    }
  }

  async function loadRoutines() {
    try {
      const routines = (await get("/top-routines?period=month")).slice(0, 3);
      $("routines").replaceChildren(...routines.map((routine) => {
        const item = element("li", "cp-rank__item");
        const link = element("a", "cp-rank__link");
        link.href = "routine.html?id=" + encodeURIComponent(routine.id);
        const rating = Number(routine.ratingCount) > 0 ? " · ★ " + Number(routine.averageRating).toFixed(1) : "";
        link.append(element("span", "cp-rank__title", routine.title || "Routine"),
            element("span", "cp-rank__meta", (routine.authorName || "User") + " · " + count(routine.likeCount, "like", "likes") + rating));
        item.append(link);
        return item;
      }));
      status("routinesStatus", routines.length ? "" : "No top routines for the last 30 days yet.");
    } catch (error) {
      $("routines").replaceChildren();
      status("routinesStatus", "Popular routines could not be loaded right now.");
    }
  }

  loadHighlights();
  loadRoutines();
})();
