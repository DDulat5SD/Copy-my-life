// Posts: the one implementation behind posts.html, the profile's Posts section and the
// community feed (community.html, options.feed). mount() draws into its root once; mounting the
// same root again only reloads the posts.
(function () {

  // The community feed's action icons (decorative; each button also says what it does).
  const ICONS = {
    like: `<svg class="cp-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 20.5s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7.6a4.3 4.3 0 0 1 7.5 2.7c0 5.6-7.5 10.2-7.5 10.2z"/></svg>`,
    comment: `<svg class="cp-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M20 12.5a7.5 7.5 0 0 1-11 6.6L4.5 20l1-4.1A7.5 7.5 0 1 1 20 12.5z"/></svg>`,
    save: `<svg class="cp-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M7 4h10a1 1 0 0 1 1 1v15l-6-4-6 4V5a1 1 0 0 1 1-1z"/></svg>`,
    report: `<svg class="cp-icon" viewBox="0 0 24 24" aria-hidden="true"><path d="M5 21V4M5 4h11l-2 4 2 4H5"/></svg>`
  };

  // A long caption is shortened in the feed until "Read more".
  const LONG_TEXT = 420;

  // Authors' Rewards cosmetics (user-cosmetics.js); without that script names and avatars
  // look as they always did.
  function looks() {
    return window.CopyMyLifeCosmetics || {avatarClass: () => "", nameHtml: (name) => name};
  }

  // prefix keeps element ids unique when the profile shows this next to the to-do section.
  function template(prefix, heading) {
    const id = (name) => `id="${prefix}${name}" data-part="${name}"`;

    return `
      ${heading ? `
      <div class="page-head">
        <h1 ${id("pageTitle")}>My posts</h1>
        <p ${id("pageSubtitle")}>Share a moment of your day. Each post is private until you make it public.</p>
      </div>` : ""}

      <p class="page-message" ${id("pageMessage")} role="alert" hidden></p>

      <div class="post-tabs" ${id("postTabs")} role="tablist" aria-label="Posts" hidden>
        <button type="button" class="mc-btn mc-btn--ghost post-tab" data-view="mine" role="tab" aria-selected="true">My posts</button>
        <button type="button" class="mc-btn mc-btn--ghost post-tab" data-view="saved" role="tab" aria-selected="false">Saved posts</button>
      </div>

      <form class="mc-card mc-form" ${id("newPostForm")} novalidate hidden>
        <textarea class="mc-textarea" ${id("newPostText")} maxlength="2000"
                  placeholder="What did you do today?" aria-label="Post text"></textarea>
        <input type="file" ${id("newPostImage")} accept="image/jpeg,image/png,image/webp,image/gif" aria-label="Photo">
        <label class="mc-check"><input type="checkbox" ${id("newPostPublic")}> Public</label>
        <button class="mc-btn" type="submit">Post</button>
        <p class="mc-hint">Photos: JPEG, PNG, WebP or GIF up to 5 MB. Video is not supported.</p>
      </form>

      <p class="mc-status" ${id("postsLoading")} role="status">Loading your posts…</p>
      <p class="mc-empty" ${id("postsEmpty")} hidden></p>

      <div ${id("posts")}></div>

      <div class="cp-more" ${id("moreBox")} hidden>
        <button type="button" class="cp-btn cp-btn--ghost" ${id("loadMore")}>Load more posts</button>
      </div>`;
  }

  function mount(root, options) {
    if (root.postsApp) {
      root.postsApp.reload();
      return root.postsApp;
    }

    const token = options.token;
    // A viewed user shows that user's public posts, read-only.
    const viewedUserId = options.viewedUserId == null ? null : Number(options.viewedUserId);
    // itemId shows that one post only, as the server allows it (its owner, or anyone when public),
    // with its comments open.
    const itemId = options.itemId == null ? null : Number(options.itemId);
    // The community feed: everyone's public posts, sorted "latest", "popular" or "following",
    // a page at a time (GET /posts/feed). The page around it draws the heading and filters.
    const feed = options.feed ? {sort: options.feed, page: 0, hasMore: false, busy: false, request: 0, failed: null} : null;
    const owner = viewedUserId === null && itemId === null && feed === null;

    root.innerHTML = template(options.idPrefix || "", options.heading !== false && feed === null);

    const $ = (name) => root.querySelector(`[data-part="${name}"]`);
    const esc = SafeDom.escapeHtml;

    let posts = [];
    // US-16: the owner's own posts ("mine") or the posts they saved ("saved").
    let view = "mine";
    let pendingDeleteId = null;
    let editingId = null;

    // US-15: likes and comments. Kept per post id across re-renders.
    const likeBusy = new Set();
    const saveBusy = new Set();
    const openComments = new Set();
    const comments = new Map();        // id -> {state: "loading" | "ready" | "error", items, error}
    const drafts = new Map();          // id -> comment being typed
    const commentErrors = new Map();   // id -> why the last comment was refused
    const sending = new Set();
    let pendingCommentDelete = null;

    // body is FormData for writes (the browser sets its multipart boundary), or a JSON string.
    async function request(url, method = "GET", body) {
      const headers = {"Authorization": "Bearer " + token};

      if (typeof body === "string") {
        headers["Content-Type"] = "application/json";
      }

      const response = await fetch(url, {method, headers, body});

      // Without an accepted token the server answers 401 or 403: the visitor signs in again.
      if (response.status === 401 || response.status === 403) {
        CopyMyLifeSession.sessionEnded();
        throw new Error("Your session has ended.");
      }

      const text = await response.text();
      const data = text ? JSON.parse(text) : null;

      if (!response.ok) {
        throw new Error((data && data.message) || "Something went wrong. Please try again.");
      }

      return data;
    }

    function form(fields) {
      const data = new FormData();
      Object.entries(fields).forEach(([key, value]) => {
        if (value !== undefined && value !== null) data.append(key, value);
      });
      return data;
    }

    function showMessage(text) {
      $("pageMessage").textContent = text || "";
      $("pageMessage").hidden = !text;
    }

    function replace(updated) {
      posts = posts.map((post) => (post.id === updated.id ? updated : post));
    }

    function feedUrl(page) {
      return "/posts/feed?sort=" + encodeURIComponent(feed.sort) + "&page=" + page + "&size=10";
    }

    // A newer sort or page answers last; an older answer is dropped, not shown.
    async function loadFeed(more) {
      const asked = ++feed.request;
      feed.busy = true;
      $("postsLoading").hidden = more;
      if (!more) {
        posts = [];
        $("postsEmpty").hidden = true;
        $("posts").innerHTML = "";
      }
      $("moreBox").hidden = !more;
      $("loadMore").disabled = true;
      $("loadMore").textContent = "Loading…";
      try {
        const data = await request(feedUrl(more ? feed.page + 1 : 0));
        if (asked !== feed.request) return;
        const known = new Set(posts.map((post) => post.id));
        posts = posts.concat(data.posts.filter((post) => !known.has(post.id)));
        feed.page = data.page;
        feed.hasMore = data.hasMore;
        feed.failed = null;
        showMessage("");
      } catch (error) {
        if (asked !== feed.request) return;
        // "Try again" repeats what failed: the first page, or the next one.
        feed.failed = more ? "more" : "first";
        showMessage((more ? "More posts could not be loaded. " : "Posts could not be loaded. ")
            + (error instanceof TypeError ? "Check your connection and try again." : error.message));
      }
      feed.busy = false;
      $("postsLoading").hidden = true;
      render();
    }

    async function load() {
      if (feed) {
        return loadFeed(false);
      }
      $("postsLoading").hidden = false;
      try {
        posts = itemId !== null
            ? [await request("/posts/" + itemId)]
            : await request(!owner ? "/users/" + viewedUserId + "/posts"
                : view === "saved" ? "/saved-posts" : "/posts");
        showMessage("");
      } catch (error) {
        posts = [];
        showMessage(owner ? error.message
            : itemId !== null ? "This post is not available." : "This user's posts are not available.");
      }
      $("postsLoading").hidden = true;
      render();
    }

    function when(value) {
      const date = new Date(value);
      return isNaN(date) ? "" : date.toLocaleDateString("en-US", {year: "numeric", month: "short", day: "numeric"});
    }

    function badge(post) {
      // US-25: only the author still sees a post an administrator hid.
      const hidden = post.hiddenByAdmin
          ? `<span class="visibility-badge post-hidden-badge">Hidden by an administrator</span>`
          : "";
      return (post.isPublic
          ? `<span class="visibility-badge visibility-badge--public">Public</span>`
          : `<span class="visibility-badge visibility-badge--private">Private</span>`) + hidden;
    }

    // The picture is filled in by loadPhotos(); photo files are never public.
    function photo(post) {
      return post.imageUrl
          ? `<div class="post__image"><img data-photo="${Number(post.id)}" alt="Photo shared by ${esc(post.authorName)}"></div>`
          : "";
    }

    // Each photo is asked of its post with the token, so only those who may see the post get it.
    // Kept per post version, so a re-render does not fetch it again.
    const photoUrls = new Map();

    function photoUrl(post) {
      const key = post.id + ":" + post.updatedAt;

      if (!photoUrls.has(key)) {
        photoUrls.set(key, fetch("/posts/" + Number(post.id) + "/image", {
          headers: {"Authorization": "Bearer " + token}
        })
            .then((response) => (response.ok ? response.blob() : null))
            .then((blob) => (blob && blob.type.startsWith("image/") ? URL.createObjectURL(blob) : ""))
            .catch(() => ""));
      }

      return photoUrls.get(key);
    }

    async function loadPhotos() {
      for (const img of $("posts").querySelectorAll("img[data-photo]")) {
        const post = posts.find((item) => item.id === Number(img.dataset.photo));

        if (!post || !post.imageUrl) continue;

        const url = await photoUrl(post);

        if (url && img.isConnected) {
          img.src = url;
        }
      }
    }

    function body(post) {
      if (owner && editingId === Number(post.id)) {
        return `
          <form class="mc-form edit-form" novalidate>
            <textarea class="mc-textarea" name="text" maxlength="2000" aria-label="Post text">${esc(post.text || "")}</textarea>
            <input type="file" name="image" accept="image/jpeg,image/png,image/webp,image/gif" aria-label="Replace photo">
            ${post.imageUrl ? `<label class="mc-check"><input type="checkbox" name="removeImage"> Remove photo</label>` : ""}
            <button class="mc-btn" type="button" data-action="save">Save</button>
            <button class="mc-btn mc-btn--ghost" type="button" data-action="cancel-edit">Cancel</button>
          </form>`;
      }

      return `${post.text ? `<p class="post__text">${esc(post.text)}</p>` : ""}${photo(post)}`;
    }

    function ownerControls(post) {
      if (pendingDeleteId === Number(post.id)) {
        return `
          <div class="confirm" role="group" aria-label="Confirm delete">
            <span>Delete this post${post.imageUrl ? " and its photo" : ""}? This cannot be undone.</span>
            <button type="button" class="mc-btn mc-btn--danger-solid" data-action="confirm-delete">Delete</button>
            <button type="button" class="mc-btn mc-btn--ghost" data-action="cancel-delete">Cancel</button>
          </div>`;
      }

      if (editingId === Number(post.id)) {
        return "";
      }

      return `
        <div class="mc-actions">
          <button type="button" class="mc-btn mc-btn--ghost" data-action="toggle-visibility">
            ${post.isPublic ? "Make private" : "Make public"}
          </button>
          <button type="button" class="mc-btn mc-btn--ghost" data-action="edit">Edit</button>
          <button type="button" class="mc-btn mc-btn--danger" data-action="delete">Delete</button>
        </div>`;
    }

    // ---- the community feed's card ----

    const expanded = new Set();

    function initial(name) {
      return esc((String(name || "").trim().charAt(0) || "?").toUpperCase());
    }

    // The picture when the author has a safe one, else their initial; a picture that fails to
    // load falls back to the initial too (see the error listener below).
    function avatar(name, url, size, cosmetics) {
      const safe = SafeDom.safeImageUrl(url);
      return `
        <span class="cp-avatar cp-avatar--${size}${looks().avatarClass(cosmetics)}" aria-hidden="true">
          ${safe ? `<img class="cp-avatar__img" src="${esc(safe)}" alt="">` : ""}
          <span class="cp-avatar__initial"${safe ? " hidden" : ""}>${initial(name)}</span>
        </span>`;
    }

    // The author's public profile; their own posts lead to their own profile page.
    function profileHref(item) {
      return item.ownedByMe ? "profile.html" : "user-profile.html?id=" + encodeURIComponent(item.authorId);
    }

    function stamp(value) {
      const date = new Date(value);
      return isNaN(date) ? "" : date.toLocaleString("en-US", {year: "numeric", month: "short", day: "numeric", hour: "2-digit", minute: "2-digit"});
    }

    function feedText(post) {
      if (!post.text) return "";
      const id = Number(post.id);
      const long = post.text.length > LONG_TEXT && !expanded.has(id);
      const shown = long ? post.text.slice(0, LONG_TEXT).trimEnd() + "…" : post.text;
      return `
        <p class="cp-post__text">${esc(shown)}</p>
        ${long ? `<button type="button" class="cp-link" data-social="expand">Read more</button>` : ""}`;
    }

    function feedCard(post) {
      return `
        <article class="cp-post post" data-id="${Number(post.id)}">
          <header class="cp-post__head">
            <a class="cp-author" href="${esc(profileHref(post))}">
              ${avatar(post.authorName, post.authorAvatarUrl, "md", post.authorCosmetics)}
              <span class="cp-author__text">
                <span class="cp-author__name">${looks().nameHtml(esc(post.authorName || "User"), post.authorCosmetics)}</span>
                <span class="cp-author__meta">${post.authorUsername ? "@" + esc(post.authorUsername) + " · " : ""}<time datetime="${esc(post.createdAt)}" title="${esc(stamp(post.createdAt))}">${esc(when(post.createdAt))}</time></span>
              </span>
            </a>
            ${post.ownedByMe ? `<span class="cp-chip">Your post</span>` : ""}
          </header>
          ${feedText(post)}
          ${photo(post)}
          ${feedSocial(post)}
        </article>`;
    }

    function feedSocial(post) {
      const id = Number(post.id);
      const liked = post.likedByMe === true;
      const saved = post.savedByMe === true;
      const open = openComments.has(id);

      return `
        <div class="cp-actions">
          <button type="button" class="cp-action cp-action--like${liked ? " is-on" : ""}" data-social="like"
                  aria-pressed="${liked}" ${likeBusy.has(id) ? "disabled" : ""}>
            ${ICONS.like}<span>${liked ? "Liked" : "Like"}</span><span class="cp-action__count">${Number(post.likeCount) || 0}</span>
          </button>
          <button type="button" class="cp-action" data-social="toggle-comments" aria-expanded="${open}">
            ${ICONS.comment}<span>Comment</span><span class="cp-action__count">${Number(post.commentCount) || 0}</span>
          </button>
          ${savable(post) ? `
          <button type="button" class="cp-action cp-action--save${saved ? " is-on" : ""}" data-social="save"
                  aria-pressed="${saved}" ${saveBusy.has(id) ? "disabled" : ""}>${ICONS.save}<span>${saved ? "Saved" : "Save"}</span></button>` : ""}
          ${reportable(post) ? `
          <button type="button" class="cp-action cp-action--report" data-social="report-post">${ICONS.report}<span>Report</span></button>` : ""}
        </div>
        ${open ? commentSection(id) : ""}`;
    }

    function render() {
      const mine = owner && view === "mine";

      $("newPostForm").hidden = !mine;
      $("postTabs").hidden = !owner;
      $("postTabs").querySelectorAll("[data-view]").forEach((tab) => {
        tab.setAttribute("aria-selected", String(tab.dataset.view === view));
      });

      if (!owner && $("pageTitle")) {
        const author = posts[0] && posts[0].authorUsername ? "@" + posts[0].authorUsername : "this user";
        $("pageTitle").textContent = "Posts";
        $("pageSubtitle").textContent = "Public posts by " + author + ".";
      }

      if (feed) {
        $("postsEmpty").textContent = feed.sort === "following"
            ? "No public posts from people you follow yet. Follow members from their profiles to see their posts here."
            : "No public posts yet. Share one from your profile and make it public to start the conversation.";
        $("postsEmpty").hidden = posts.length > 0 || feed.busy || feed.failed === "first";
        $("moreBox").hidden = feed.busy ? $("moreBox").hidden : !(feed.hasMore || feed.failed);
        $("loadMore").textContent = feed.busy ? "Loading…" : feed.failed ? "Try again" : "Load more posts";
        $("loadMore").disabled = feed.busy;
        $("posts").innerHTML = posts.map(feedCard).join("");
        loadPhotos();
        return;
      }

      $("postsEmpty").textContent = mine
          ? "You have not posted anything yet. Share your first post above."
          : owner
              ? "You have not saved any posts yet. Use Save on a public post to keep it here."
              : "No public posts yet.";
      $("postsEmpty").hidden = posts.length > 0;

      $("posts").innerHTML = posts.map((post) => `
        <article class="mc-card post" data-id="${Number(post.id)}">
          <div class="mc-head">
            <span class="post__meta">${looks().nameHtml(esc(post.authorName), post.authorCosmetics)}${post.authorUsername ? " · @" + esc(post.authorUsername) : ""} · ${esc(when(post.createdAt))}</span>
            ${badge(post)}
          </div>
          ${body(post)}
          ${mine ? ownerControls(post) : ""}
          ${social(post)}
        </article>`).join("");

      loadPhotos();
    }

    // US-24: someone else's post or comment can be reported, on pages that load report-dialog.js.
    function reportable(item) {
      return item.ownedByMe !== true && Boolean(window.CopyMyLifeReport);
    }

    // ---- likes and comments (US-15) ----

    function social(post) {
      const id = Number(post.id);
      const liked = post.likedByMe === true;
      const likes = Number(post.likeCount) || 0;
      const count = Number(post.commentCount) || 0;
      const open = openComments.has(id);

      return `
        <div class="post-social">
          <button type="button" class="mc-btn mc-btn--ghost post-like${liked ? " post-like--on" : ""}" data-social="like"
                  aria-pressed="${liked}" ${likeBusy.has(id) ? "disabled" : ""}>
            <span aria-hidden="true">${liked ? "♥" : "♡"}</span>
            <span class="post-like__label">${liked ? "Liked" : "Like"}</span>
            <span class="post-like__count">${likes}</span>
          </button>
          <button type="button" class="mc-btn mc-btn--ghost post-comments-toggle" data-social="toggle-comments"
                  aria-expanded="${open}">
            ${open ? "Hide comments" : "Comments"} (<span class="post-comments__count">${count}</span>)
          </button>
          ${savable(post) ? saveButton(post) : ""}
          ${reportable(post) ? `<button type="button" class="mc-btn mc-btn--ghost post-report" data-social="report-post">Report</button>` : ""}
        </div>
        ${open ? commentSection(id) : ""}`;
    }

    function commentSection(id) {
      const thread = comments.get(id) || {state: "loading", items: []};
      let content;

      if (thread.state === "loading") {
        content = `<p class="post-comments__status">Loading comments…</p>`;
      } else if (thread.state === "error") {
        content = `
          <p class="post-comments__status post-comments__status--error" role="alert">${esc(thread.error)}</p>
          <button type="button" class="mc-btn mc-btn--ghost" data-social="retry-comments">Try again</button>`;
      } else if (thread.items.length === 0) {
        content = `<p class="post-comments__status post-comments__empty">No comments yet. Be the first to comment.</p>`;
      } else {
        content = `<ul class="post-comments__list">${thread.items.map(comment).join("")}</ul>`;
      }

      const error = commentErrors.get(id);

      return `
        <section class="post-comments" aria-label="Comments">
          ${content}
          <form class="mc-form post-comment-form" novalidate>
            <input class="mc-input" name="comment" maxlength="1000" autocomplete="off"
                   placeholder="Write a comment…" aria-label="Write a comment" value="${esc(drafts.get(id) || "")}">
            <button class="mc-btn" type="submit" ${sending.has(id) ? "disabled" : ""}>
              ${sending.has(id) ? "Sending…" : "Comment"}
            </button>
          </form>
          <p class="post-comments__status post-comments__status--error post-comment-error" role="alert" ${error ? "" : "hidden"}>${esc(error || "")}</p>
        </section>`;
    }

    function comment(item) {
      const id = Number(item.id);
      let controls = "";

      if (item.ownedByMe && pendingCommentDelete === id) {
        controls = `
          <div class="confirm" role="group" aria-label="Confirm delete">
            <span>Delete your comment?</span>
            <button type="button" class="mc-btn mc-btn--danger-solid" data-social="confirm-delete-comment" data-comment="${id}">Delete</button>
            <button type="button" class="mc-btn mc-btn--ghost" data-social="cancel-delete-comment">Cancel</button>
          </div>`;
      } else if (item.ownedByMe) {
        controls = `<button type="button" class="mc-btn mc-btn--danger post-comment__delete" data-social="delete-comment" data-comment="${id}">Delete</button>`;
      } else if (reportable(item)) {
        controls = `<button type="button" class="mc-btn mc-btn--ghost post-comment__report" data-social="report-comment" data-comment="${id}">Report</button>`;
      }

      return `
        <li class="post-comment${feed ? " cp-comment" : ""}" data-comment="${id}">
          ${feed ? avatar(item.authorName, item.authorAvatarUrl, "sm", item.authorCosmetics) : ""}
          <div class="post-comment__head">
            <span class="post-comment__author">${looks().nameHtml(esc(item.authorName || "User"), item.authorCosmetics)}</span>
            <span class="post-comment__meta">${item.authorUsername ? "@" + esc(item.authorUsername) + " · " : ""}${esc(when(item.createdAt))}</span>
          </div>
          <p class="post-comment__text">${esc(item.text)}</p>
          ${controls}
        </li>`;
    }

    // ---- bookmarks (US-16) ----

    function savable(post) {
      return post.ownedByMe !== true && post.isPublic === true;
    }

    function saveButton(post) {
      const id = Number(post.id);
      const saved = post.savedByMe === true;
      return `
          <button type="button" class="mc-btn mc-btn--ghost post-save${saved ? " post-save--on" : ""}" data-social="save"
                  aria-pressed="${saved}" ${saveBusy.has(id) ? "disabled" : ""}>${saved ? "Saved" : "Save"}</button>`;
    }

    async function toggleSave(id) {
      const post = posts.find((item) => item.id === id);

      if (!post || saveBusy.has(id)) return;

      saveBusy.add(id);
      render();

      try {
        if (post.savedByMe) {
          await request("/saved-posts/" + id, "DELETE");
          setPost(id, {savedByMe: false});
          if (owner && view === "saved") {
            posts = posts.filter((item) => item.id !== id);
          }
        } else {
          replace(await request("/saved-posts/" + id, "POST"));
        }
        showMessage("");
      } catch (error) {
        showMessage(error.message);
      } finally {
        saveBusy.delete(id);
        render();
      }
    }

    function setPost(id, changes) {
      posts = posts.map((post) => (post.id === id ? {...post, ...changes} : post));
    }

    async function toggleLike(id) {
      const post = posts.find((item) => item.id === id);

      if (!post || likeBusy.has(id)) return;

      likeBusy.add(id);
      render();

      try {
        // The count shown is the one the server stored, never a guess.
        const result = await request("/posts/" + id + "/like", post.likedByMe ? "DELETE" : "POST");
        setPost(id, {likeCount: result.likeCount, likedByMe: result.likedByMe});
        showMessage("");
      } catch (error) {
        showMessage(error.message);
      } finally {
        likeBusy.delete(id);
        render();
      }
    }

    async function loadComments(id) {
      comments.set(id, {state: "loading", items: []});
      render();

      try {
        const items = await request("/posts/" + id + "/comments");
        comments.set(id, {state: "ready", items});
        setPost(id, {commentCount: items.length});
      } catch (error) {
        comments.set(id, {state: "error", items: [], error: "Comments could not be loaded. " + error.message});
      }
      render();
    }

    async function sendComment(id) {
      const text = (drafts.get(id) || "").trim();

      if (!text) {
        commentErrors.set(id, "Write a comment first.");
        render();
        return;
      }

      sending.add(id);
      commentErrors.delete(id);
      render();

      try {
        const created = await request("/posts/" + id + "/comments", "POST", JSON.stringify({text}));
        const thread = comments.get(id);
        if (thread && thread.state === "ready") {
          thread.items = [...thread.items, created];
        }
        drafts.delete(id);
        const post = posts.find((item) => item.id === id);
        setPost(id, {commentCount: (Number(post && post.commentCount) || 0) + 1});
      } catch (error) {
        commentErrors.set(id, error.message);
      } finally {
        sending.delete(id);
        render();
      }
    }

    async function deleteComment(id, commentId) {
      try {
        await request("/posts/" + id + "/comments/" + commentId, "DELETE");
        const thread = comments.get(id);
        if (thread) {
          thread.items = thread.items.filter((item) => Number(item.id) !== commentId);
        }
        const post = posts.find((item) => item.id === id);
        setPost(id, {commentCount: Math.max(0, (Number(post && post.commentCount) || 0) - 1)});
        commentErrors.delete(id);
      } catch (error) {
        commentErrors.set(id, error.message);
      }
      pendingCommentDelete = null;
      render();
    }

    function onSocial(button, id) {
      switch (button.dataset.social) {
        case "like":
          toggleLike(id);
          break;
        case "save":
          toggleSave(id);
          break;
        case "toggle-comments":
          if (openComments.has(id)) {
            openComments.delete(id);
            render();
          } else {
            openComments.add(id);
            loadComments(id);
          }
          break;
        case "retry-comments":
          loadComments(id);
          break;
        case "delete-comment":
          pendingCommentDelete = Number(button.dataset.comment);
          render();
          break;
        case "cancel-delete-comment":
          pendingCommentDelete = null;
          render();
          break;
        case "confirm-delete-comment":
          deleteComment(id, Number(button.dataset.comment));
          break;
        case "report-post":
          window.CopyMyLifeReport.open({type: "POST", id, token});
          break;
        case "expand":
          expanded.add(id);
          render();
          break;
        case "report-comment":
          window.CopyMyLifeReport.open({type: "POST_COMMENT", id: Number(button.dataset.comment), token});
          break;
      }
    }

    $("posts").addEventListener("input", (event) => {
      const field = event.target.closest(".post-comment-form [name=comment]");
      if (field) {
        drafts.set(Number(field.closest(".post").dataset.id), field.value);
      }
    });

    $("posts").addEventListener("submit", (event) => {
      const formElement = event.target.closest(".post-comment-form");
      if (!formElement) return;
      event.preventDefault();
      const id = Number(formElement.closest(".post").dataset.id);
      drafts.set(id, formElement.querySelector("[name=comment]").value);
      sendComment(id);
    });

    async function run(action) {
      try {
        await action();
        showMessage("");
      } catch (error) {
        showMessage(error.message);
      }
      render();
    }

    // An empty field is explained right under it, never in a browser bubble.
    function fieldError(formElement, text) {
      const input = formElement.querySelector(".mc-input, .mc-textarea");
      let error = formElement.querySelector(".mc-field-error");

      if (!error) {
        error = document.createElement("p");
        error.className = "mc-field-error";
        error.setAttribute("role", "alert");
        if (input.classList.contains("mc-textarea")) {
          input.insertAdjacentElement("afterend", error);
        } else {
          formElement.appendChild(error);
        }
      }

      error.textContent = text;
      error.hidden = !text;
      input.setAttribute("aria-invalid", String(Boolean(text)));

      if (text) {
        input.focus();
      }

      return !text;
    }

    $("newPostForm").addEventListener("submit", (event) => {
      event.preventDefault();
      const file = $("newPostImage").files[0];
      if (!fieldError(event.target, $("newPostText").value.trim() || file ? "" : "Write something or add a photo.")) return;
      // BUG-006: one post per press of Publish, however often it is clicked while sending.
      const publish = event.target.querySelector('button[type="submit"], button:not([type])');
      if (publish && publish.disabled) return;
      if (publish) publish.disabled = true;
      run(async () => {
        const created = await request("/posts", "POST", form({
          text: $("newPostText").value,
          isPublic: $("newPostPublic").checked,
          image: file
        }));
        posts = [created, ...posts];
        $("newPostForm").reset();
      }).finally(() => {
        if (publish) publish.disabled = false;
      });
    });

    $("posts").addEventListener("click", (event) => {
      const socialButton = event.target.closest("button[data-social]");
      if (socialButton) {
        onSocial(socialButton, Number(socialButton.closest(".post").dataset.id));
        return;
      }

      const button = event.target.closest("button[data-action]");
      if (!button) return;
      const card = button.closest(".post");
      const id = Number(card.dataset.id);
      const post = posts.find((item) => item.id === id);

      switch (button.dataset.action) {
        case "toggle-visibility":
          run(async () => replace(await request("/posts/" + id, "PUT", form({isPublic: !post.isPublic}))));
          break;
        case "edit":
          editingId = id;
          render();
          break;
        case "cancel-edit":
          editingId = null;
          render();
          break;
        case "save": {
          const editor = card.querySelector(".edit-form");
          const removeImage = editor.querySelector('[name="removeImage"]');
          run(async () => {
            replace(await request("/posts/" + id, "PUT", form({
              text: editor.querySelector('[name="text"]').value,
              image: editor.querySelector('[name="image"]').files[0],
              removeImage: removeImage ? removeImage.checked : false
            })));
            editingId = null;
          });
          break;
        }
        case "delete":
          pendingDeleteId = id;
          render();
          break;
        case "cancel-delete":
          pendingDeleteId = null;
          render();
          break;
        case "confirm-delete":
          run(async () => {
            await request("/posts/" + id, "DELETE");
            posts = posts.filter((item) => item.id !== id);
            pendingDeleteId = null;
          });
          break;
      }
    });

    $("postTabs").addEventListener("click", (event) => {
      const tab = event.target.closest("[data-view]");
      if (!tab || tab.dataset.view === view) return;
      view = tab.dataset.view;
      pendingDeleteId = null;
      editingId = null;
      load();
    });

    if (feed) {
      $("loadMore").addEventListener("click", () => {
        if (!feed.busy) loadFeed(feed.failed !== "first" && posts.length > 0);
      });
      // error does not bubble: listen while it travels down to the avatar.
      $("posts").addEventListener("error", (event) => {
        const img = event.target;
        if (img.classList && img.classList.contains("cp-avatar__img")) {
          img.hidden = true;
          img.nextElementSibling.hidden = false;
        }
      }, true);
    }

    // sort(name) shows the feed in another order (latest, popular or following) from its first page.
    root.postsApp = {
      reload: load,
      sort: (name) => {
        if (!feed) return;
        feed.sort = name;
        feed.failed = null;
        loadFeed(false);
      }
    };
    load().then(() => {
      if (itemId !== null && posts.length === 1 && !openComments.has(itemId)) {
        openComments.add(itemId);
        loadComments(itemId);
      }
    });
    return root.postsApp;
  }

  window.CopyMyLifePosts = {mount};
})();
