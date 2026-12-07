(function () {
  "use strict";

  /* ========================================================================
     1. CONFETTI CELEBRATION ENGINE
     ======================================================================== */
  var confettiCanvas = document.getElementById("confetti-canvas");
  var confettiCtx = confettiCanvas ? confettiCanvas.getContext("2d") : null;
  var particles = [];
  var animId = null;

  function resizeConfetti() {
    if (!confettiCanvas) return;
    confettiCanvas.width = window.innerWidth;
    confettiCanvas.height = window.innerHeight;
  }
  window.addEventListener("resize", resizeConfetti);
  resizeConfetti();

  function burstConfetti(originEl, palette, count) {
    if (!confettiCanvas || !confettiCtx) return;
    if (window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;

    var rect = originEl ? originEl.getBoundingClientRect() : null;
    var cx = rect ? rect.left + rect.width / 2 : window.innerWidth / 2;
    var cy = rect ? rect.top + rect.height / 2 : window.innerHeight * 0.4;
    var colors = palette || ["#58cc02", "#ffc800", "#1cb0f6", "#a855f7", "#ff9600", "#f43f5e"];
    var total = count || 48;

    for (var i = 0; i < total; i++) {
      var angle = -Math.PI / 2 + (Math.random() - 0.5) * Math.PI * 1.35;
      var speed = 5 + Math.random() * 9.5;
      particles.push({
        x: cx,
        y: cy,
        vx: Math.cos(angle) * speed,
        vy: Math.sin(angle) * speed - 2,
        w: 7 + Math.random() * 6,
        h: 5 + Math.random() * 5,
        color: colors[Math.floor(Math.random() * colors.length)],
        rot: Math.random() * Math.PI * 2,
        vrot: (Math.random() - 0.5) * 0.25,
        alpha: 1
      });
    }

    if (!animId) {
      stepConfetti();
    }
  }

  function stepConfetti() {
    if (!confettiCtx || !confettiCanvas) return;
    confettiCtx.clearRect(0, 0, confettiCanvas.width, confettiCanvas.height);

    for (var i = particles.length - 1; i >= 0; i--) {
      var p = particles[i];
      p.x += p.vx;
      p.y += p.vy;
      p.vy += 0.26;
      p.vx *= 0.99;
      p.rot += p.vrot;
      if (p.y > confettiCanvas.height - 60) {
        p.alpha -= 0.04;
      }
      if (p.alpha <= 0 || p.y > confettiCanvas.height + 30) {
        particles.splice(i, 1);
        continue;
      }
      confettiCtx.save();
      confettiCtx.globalAlpha = Math.max(0, p.alpha);
      confettiCtx.translate(p.x, p.y);
      confettiCtx.rotate(p.rot);
      confettiCtx.fillStyle = p.color;
      confettiCtx.fillRect(-p.w / 2, -p.h / 2, p.w, p.h);
      confettiCtx.restore();
    }

    if (particles.length > 0) {
      animId = requestAnimationFrame(stepConfetti);
    } else {
      animId = null;
      confettiCtx.clearRect(0, 0, confettiCanvas.width, confettiCanvas.height);
    }
  }

  /* ========================================================================
     2. LANGUAGE STATE (SV DEFAULT + EN TOGGLE)
     ======================================================================== */
  var currentLang = "sv";

  function t(svText, enText) {
    return currentLang === "en" ? enText : svText;
  }

  /* ========================================================================
     3. HERO LIVE STORY HIGHLIGHTER & SYLLABLE POPOVER
     ======================================================================== */
  var STORY_WORDS = [
    { text: "Lixo", syl: "Lix-o", sv: "Den nyfikna katten som leder expeditionen.", en: "The curious cat leading the expedition." },
    { text: "är", syl: "är", sv: "Berättar vad någon är just nu.", en: "Swedish for 'is'." },
    { text: "en", syl: "en", sv: "Ett litet ord framför t.ex. en katt.", en: "Swedish for 'a' / 'one'." },
    { text: "nyfiken", syl: "ny-fi-ken", sv: "Någon som gärna vill upptäcka och lära sig nya saker.", en: "Curious — eager to explore and learn new things." },
    { text: "katt.", syl: "katt", pause: true, sv: "Förstorad punkt hjälper barnet komma ihåg att ta en kort paus.", en: "Enlarged period trains natural reading pauses." },
    { text: "Framför", syl: "fram-för", sv: "Längre fram, mitt framför ögonen.", en: "In front of — right ahead of them." },
    { text: "dem", syl: "dem", sv: "Uttalas ofta 'dom' i talad svenska!", en: "Often pronounced 'dom' in spoken Swedish!" },
    { text: "står", syl: "står", sv: "Finns eller reser sig på platsen.", en: "Stands — rises right ahead." },
    { text: "en", syl: "en", sv: "Visar att det kommer en sak.", en: "Swedish article 'a'." },
    { text: "grön", syl: "grön", sv: "Färgen på blad och sommargräs.", en: "Green — the color of leaves." },
    { text: "djungel.", syl: "djung-el", pause: true, sv: "En varm, tät regnskog full av liv och höga träd.", en: "Jungle — a warm, dense rainforest teeming with life." }
  ];

  var storyCursor = 7;
  var selectedWordIdx = 3; // "nyfiken" shown initially
  var storyPausedUntil = 0;

  function renderHeroStory() {
    var container = document.getElementById("hero-story-words");
    var pop = document.getElementById("hero-syllable-pop");
    if (!container || !pop) return;

    container.innerHTML = "";
    STORY_WORDS.forEach(function (w, idx) {
      var btn = document.createElement("button");
      btn.type = "button";
      btn.className = "story-word" + (idx < storyCursor ? " is-read" : idx === storyCursor ? " is-active" : "");
      if (w.pause) {
        var stem = w.text.slice(0, -1);
        var mark = w.text.slice(-1);
        btn.innerHTML = stem + '<span class="pause-dot">' + mark + "</span>";
      } else {
        btn.textContent = w.text;
      }
      btn.addEventListener("click", function () {
        selectedWordIdx = idx;
        storyCursor = idx;
        storyPausedUntil = Date.now() + 6000;
        renderHeroStory();
      });
      container.appendChild(btn);
    });

    var sw = STORY_WORDS[selectedWordIdx] || STORY_WORDS[3];
    pop.innerHTML =
      "<div><strong>" +
      sw.syl +
      "</strong> &mdash; " +
      (currentLang === "en" ? sw.en : sw.sv) +
      "</div>";
  }

  setInterval(function () {
    if (Date.now() < storyPausedUntil) return;
    if (document.hidden) return;
    storyCursor = (storyCursor + 1) % STORY_WORDS.length;
    renderHeroStory();
  }, 1350);

  /* ========================================================================
     4. VECTOR FLAGS & ANALOG CLOCK HELPERS
     ======================================================================== */
  var FLAG_SVGS = {
    fi: '<svg viewBox="0 0 18 12" aria-hidden="true"><rect width="18" height="12" fill="#fff"/><rect x="5" width="3" height="12" fill="#003580"/><rect y="4.5" width="18" height="3" fill="#003580"/></svg>',
    se: '<svg viewBox="0 0 18 12" aria-hidden="true"><rect width="18" height="12" fill="#006aa7"/><rect x="5" width="2.6" height="12" fill="#fecc02"/><rect y="4.7" width="18" height="2.6" fill="#fecc02"/></svg>',
    no: '<svg viewBox="0 0 18 12" aria-hidden="true"><rect width="18" height="12" fill="#ba0c2f"/><rect x="4.6" width="3.4" height="12" fill="#fff"/><rect y="4.3" width="18" height="3.4" fill="#fff"/><rect x="5.4" width="1.8" height="12" fill="#00205b"/><rect y="5.1" width="18" height="1.8" fill="#00205b"/></svg>',
    dk: '<svg viewBox="0 0 18 12" aria-hidden="true"><rect width="18" height="12" fill="#c8102e"/><rect x="5" width="2.4" height="12" fill="#fff"/><rect y="4.8" width="18" height="2.4" fill="#fff"/></svg>',
    de: '<svg viewBox="0 0 18 12" aria-hidden="true"><rect width="18" height="4" fill="#111"/><rect y="4" width="18" height="4" fill="#dd0000"/><rect y="8" width="18" height="4" fill="#ffce00"/></svg>',
    gb: '<svg viewBox="0 0 18 12" aria-hidden="true"><rect width="18" height="12" fill="#012169"/><path d="M0,0 L18,12 M18,0 L0,12" stroke="#fff" stroke-width="2.4"/><path d="M0,0 L18,12 M18,0 L0,12" stroke="#c8102e" stroke-width="1.1"/><rect x="7.2" width="3.6" height="12" fill="#fff"/><rect y="4.2" width="18" height="3.6" fill="#fff"/><rect x="7.9" width="2.2" height="12" fill="#c8102e"/><rect y="4.9" width="18" height="2.2" fill="#c8102e"/></svg>',
    us: '<svg viewBox="0 0 18 12" aria-hidden="true"><rect width="18" height="12" fill="#fff"/><g fill="#b22234"><rect width="18" height="1.1"/><rect y="2.2" width="18" height="1.1"/><rect y="4.4" width="18" height="1.1"/><rect y="6.6" width="18" height="1.1"/><rect y="8.8" width="18" height="1.1"/><rect y="10.9" width="18" height="1.1"/></g><rect width="7.8" height="6.6" fill="#3c3b6e"/><g fill="#fff"><circle cx="1.6" cy="1.5" r="0.45"/><circle cx="3.9" cy="1.5" r="0.45"/><circle cx="6.2" cy="1.5" r="0.45"/><circle cx="2.7" cy="3.3" r="0.45"/><circle cx="5.1" cy="3.3" r="0.45"/><circle cx="1.6" cy="5.1" r="0.45"/><circle cx="3.9" cy="5.1" r="0.45"/><circle cx="6.2" cy="5.1" r="0.45"/></g></svg>',
    jp: '<svg viewBox="0 0 18 12" aria-hidden="true"><rect width="18" height="12" fill="#fff"/><circle cx="9" cy="6" r="3.5" fill="#bc002d"/></svg>',
    it: '<svg viewBox="0 0 18 12" aria-hidden="true"><rect width="6" height="12" fill="#009246"/><rect x="6" width="6" height="12" fill="#fff"/><rect x="12" width="6" height="12" fill="#ce2b37"/></svg>',
    fr: '<svg viewBox="0 0 18 12" aria-hidden="true"><rect width="6" height="12" fill="#002395"/><rect x="6" width="6" height="12" fill="#fff"/><rect x="12" width="6" height="12" fill="#ed2939"/></svg>',
    br: '<svg viewBox="0 0 18 12" aria-hidden="true"><rect width="18" height="12" fill="#009c3b"/><polygon points="9,1.3 16.3,6 9,10.7 1.7,6" fill="#ffdf00"/><circle cx="9" cy="6" r="2.5" fill="#002776"/><path d="M6.6,5.6 Q9,4.7 11.4,6.4" stroke="#fff" stroke-width="0.55" fill="none"/></svg>'
  };

  function buildClockSvg() {
    var ticks = "";
    for (var i = 0; i < 12; i++) {
      var angle = (i * 30 * Math.PI) / 180;
      var r1 = i % 3 === 0 ? 52 : 55;
      var r2 = 61;
      var x1 = 70 + Math.sin(angle) * r1;
      var y1 = 70 - Math.cos(angle) * r1;
      var x2 = 70 + Math.sin(angle) * r2;
      var y2 = 70 - Math.cos(angle) * r2;
      ticks +=
        '<line x1="' +
        x1.toFixed(1) +
        '" y1="' +
        y1.toFixed(1) +
        '" x2="' +
        x2.toFixed(1) +
        '" y2="' +
        y2.toFixed(1) +
        '" stroke="#64748b" stroke-width="' +
        (i % 3 === 0 ? "2.4" : "1.5") +
        '" stroke-linecap="round"/>';
    }
    return (
      '<div class="clock-card"><svg class="clock-svg" viewBox="0 0 140 140" role="img" aria-label="Analog clock showing 03:00">' +
      '<circle cx="70" cy="70" r="65" fill="#ffffff" stroke="#cbd5e1" stroke-width="3"/>' +
      ticks +
      '<line x1="70" y1="70" x2="70" y2="23" stroke="#1cb0f6" stroke-width="3.6" stroke-linecap="round"/>' +
      '<line x1="70" y1="70" x2="105" y2="70" stroke="#ef4444" stroke-width="4.5" stroke-linecap="round"/>' +
      '<circle cx="70" cy="70" r="4" fill="#0f172a"/>' +
      "</svg></div>"
    );
  }

  /* ========================================================================
     5. PLAYABLE SUBJECT SAMPLER (MATH, ENGLISH, FLAGS, MAP)
     ======================================================================== */
  var COUNTRY_NAMES = {
    is: { sv: "Island", en: "Iceland" },
    no: { sv: "Norge", en: "Norway" },
    se: { sv: "Sverige", en: "Sweden" },
    fi: { sv: "Finland", en: "Finland" },
    dk: { sv: "Danmark", en: "Denmark" },
    gb: { sv: "Storbritannien", en: "the United Kingdom" },
    ie: { sv: "Irland", en: "Ireland" },
    ee: { sv: "Estland", en: "Estonia" },
    lv: { sv: "Lettland", en: "Latvia" },
    lt: { sv: "Litauen", en: "Lithuania" },
    de: { sv: "Tyskland", en: "Germany" },
    pl: { sv: "Polen", en: "Poland" },
    nl: { sv: "Nederländerna", en: "the Netherlands" },
    ru: { sv: "Ryssland", en: "Russia" }
  };

  var SAMPLER_DECKS = {
    math: [
      {
        type: "clock",
        kickerSv: "KLOCKAN · SIFFERDALEN",
        kickerEn: "TELLING TIME · NUMBER VALLEY",
        promptSv: "Timvisaren pekar rakt på <strong>3</strong> och minutvisaren rakt upp på <strong>12</strong>. Vad är klockan?",
        promptEn: "The hour hand points straight at <strong>3</strong> and the minute hand straight up at <strong>12</strong>. What time is it? (In Swedish)",
        choices: ["04:30", "02:30", "03:30", "03:00"],
        answer: 3,
        hintSv: "När blå minutvisaren pekar rakt upp på 12 är det hel timme (:00).",
        hintEn: "When the blue minute hand points straight up at 12, it is a full hour (:00)."
      },
      {
        type: "choice",
        kickerSv: "TIOTALSÖVERGÅNG · SIFFERDALEN",
        kickerEn: "BRIDGING TEN · NUMBER VALLEY",
        promptSv: "Vad blir <strong>8 + 7</strong>?",
        promptEn: "What is <strong>8 + 7</strong>?",
        choices: ["13", "14", "15", "16"],
        answer: 2,
        hintSv: "Dela upp 7 i 2 + 5: först tiokompisen 8 + 2 = 10, och sedan + 5!",
        hintEn: "Split 7 into 2 + 5: make ten first (8 + 2 = 10), then add 5!"
      },
      {
        type: "choice",
        kickerSv: "TVÅSTEGSPROBLEM · BANA 96",
        kickerEn: "TWO-STEP WORD PROBLEM · LEVEL 96",
        promptSv: "Lixo har <strong>14</strong> blåbär. Han plockar <strong>8</strong> till och ger <strong>5</strong> till Billy. Hur många har Lixo kvar?",
        promptEn: "Lixo has <strong>14</strong> blueberries. He picks <strong>8</strong> more and gives <strong>5</strong> to Billy. How many are left?",
        choices: ["16", "17", "18", "19"],
        answer: 1,
        hintSv: "Räkna i två steg: 14 + 8 = 22. Ta sedan bort 5 därifrån!",
        hintEn: "Two steps: first 14 + 8 = 22, then subtract 5!"
      }
    ],
    english: [
      {
        type: "choice",
        kickerSv: "ENGELSKA GLOSOR · GLOSORNAS Ö",
        kickerEn: "ENGLISH VOCABULARY · TAUGHT FROM SWEDISH",
        promptSv: 'Vad betyder ordet &rdquo;<strong>forest</strong>&rdquo;?<span class="prompt-sub">(Lixo walks into the green forest.)</span>',
        promptEn: 'What does &rdquo;<strong>forest</strong>&rdquo; mean in Swedish?<span class="prompt-sub">(Lixo walks into the green forest.)</span>',
        choices: ["flod", "skog", "strand", "grotta"],
        answer: 1,
        hintSv: "Tänk på var höga gröna granar och tallar växer!",
        hintEn: "In Swedish, 'en grön skog' is where tall pine and spruce trees grow!"
      },
      {
        type: "choice",
        kickerSv: "ENGELSKA GLOSOR · EXPEDITIONEN",
        kickerEn: "ENGLISH VOCABULARY · EXPEDITION",
        promptSv: 'Vad betyder ordet &rdquo;<strong>island</strong>&rdquo;?<span class="prompt-sub">(Koko spots a small volcanic island.)</span>',
        promptEn: 'What does &rdquo;<strong>island</strong>&rdquo; mean in Swedish?<span class="prompt-sub">(Koko spots a small volcanic island.)</span>',
        choices: ["ö", "berg", "moln", "bro"],
        answer: 0,
        hintSv: "Land med vatten runt om på alla sidor (uttalas 'aj-länd', s:et är tyst!).",
        hintEn: "One of the shortest words in Swedish — a single letter with dots: 'ö'!"
      },
      {
        type: "choice",
        kickerSv: "ENGELSKA GLOSOR · AVANCERADE VARDAGSORD",
        kickerEn: "EVERYDAY ENGLISH · ADVANCED POOL",
        promptSv: 'Vad betyder ordet &rdquo;<strong>bridge</strong>&rdquo;?<span class="prompt-sub">(Billy crosses the wooden bridge.)</span>',
        promptEn: 'What does &rdquo;<strong>bridge</strong>&rdquo; mean in Swedish?<span class="prompt-sub">(Billy crosses the wooden bridge.)</span>',
        choices: ["båt", "staket", "bro", "stege"],
        answer: 2,
        hintSv: "Något man går över för att komma torrskodd över en å.",
        hintEn: "In Swedish, 'en träbro' carries you across a river!"
      }
    ],
    flags: [
      {
        type: "flags",
        kickerSv: "FLAGGOR · VÄRLDSRESAN",
        kickerEn: "FLAGS · WORLD JOURNEY",
        promptSv: "Vilken flagga har <strong>Finland</strong>?",
        promptEn: "Which flag belongs to <strong>Finland</strong>?",
        flags: ["de", "gb", "fi", "us"],
        answer: 2,
        hintSv: "Ett blått nordiskt kors på vit bakgrund — för våra grannar i öst!",
        hintEn: "A blue Nordic cross on a white background — Sweden's eastern neighbor!"
      },
      {
        type: "flags",
        kickerSv: "FLAGGOR · ASIEN",
        kickerEn: "FLAGS · ASIA",
        promptSv: "Vilken flagga har <strong>Japan</strong>?",
        promptEn: "Which flag belongs to <strong>Japan</strong>?",
        flags: ["se", "jp", "br", "it"],
        answer: 1,
        hintSv: "Solens rike — en röd sol mitt på ett vitt fält.",
        hintEn: "The Land of the Rising Sun — a crimson sun disc on white."
      },
      {
        type: "flags",
        kickerSv: "FLAGGOR · SYDAMERIKA",
        kickerEn: "FLAGS · SOUTH AMERICA",
        promptSv: "Vilken flagga har <strong>Brasilien</strong>?",
        promptEn: "Which flag belongs to <strong>Brazil</strong>?",
        flags: ["no", "fr", "br", "dk"],
        answer: 2,
        hintSv: "Grön bakgrund för regnskogen, en gul romb och ett blått stjärnklot.",
        hintEn: "Green for the rainforest, a yellow diamond, and a starry blue globe."
      }
    ],
    map: [
      {
        type: "map",
        kickerSv: "KARTAN · NORDEN",
        kickerEn: "WORLD MAP · THE NORDICS",
        promptSv: "Klicka på <strong>Sverige</strong> på kartan!",
        promptEn: "Tap <strong>Sweden (Sverige)</strong> on the map!",
        target: "se",
        neighbors: ["no", "fi"],
        neighborTextSv: "Rätt! Grannländer: Norge och Finland.",
        neighborTextEn: "Correct! Land neighbors: Norway and Finland.",
        hintSv: "Ligger mitt på den skandinaviska halvön, mellan Norge i väst och Finland i öst.",
        hintEn: "Right in the middle of the Scandinavian peninsula, between Norway and Finland."
      },
      {
        type: "map",
        kickerSv: "KARTAN · NORDEN",
        kickerEn: "WORLD MAP · THE NORDICS",
        promptSv: "Klicka på <strong>Finland</strong> på kartan!",
        promptEn: "Tap <strong>Finland</strong> on the map!",
        target: "fi",
        neighbors: ["se", "no", "ru"],
        neighborTextSv: "Rätt! Grannländer: Sverige, Norge och Ryssland.",
        neighborTextEn: "Correct! Land neighbors: Sweden, Norway, and Russia.",
        hintSv: "Tusen sjöars land — öster om Bottniska viken och Sverige!",
        hintEn: "East of the Gulf of Bothnia and Sweden!"
      },
      {
        type: "map",
        kickerSv: "KARTAN · Ö-NATIONER",
        kickerEn: "WORLD MAP · ISLAND NATIONS",
        promptSv: "Klicka på <strong>Island</strong> på kartan!",
        promptEn: "Tap <strong>Iceland (Island)</strong> on the map!",
        target: "is",
        neighbors: [],
        neighborTextSv: "Rätt! Island är ett ö-land ute i Atlanten och har inga landgränser.",
        neighborTextEn: "Correct! Iceland is an island nation in the Atlantic with no land borders.",
        hintSv: "Titta uppe till vänster ute i Nordatlanten!",
        hintEn: "Look up in the top-left out in the North Atlantic Ocean!"
      }
    ]
  };

  var samplerState = {
    subject: "math",
    qIndex: 0,
    firstTryCount: 0,
    hadIssueThisQ: false,
    hintShown: false,
    locked: false,
    finished: false,
    feedback: null // { tone, text }
  };

  function selectSubject(subj) {
    samplerState.subject = subj;
    samplerState.qIndex = 0;
    samplerState.firstTryCount = 0;
    samplerState.hadIssueThisQ = false;
    samplerState.hintShown = false;
    samplerState.locked = false;
    samplerState.finished = false;
    samplerState.feedback = null;

    document.querySelectorAll(".sampler-tab").forEach(function (tab) {
      tab.setAttribute("aria-selected", tab.getAttribute("data-subject") === subj ? "true" : "false");
    });
    renderSampler();
  }

  function renderSampler() {
    var stage = document.getElementById("sampler-stage");
    if (!stage) return;

    var deck = SAMPLER_DECKS[samplerState.subject];
    if (samplerState.finished) {
      var ft = samplerState.firstTryCount;
      var stars = ft === 3 ? 3 : ft === 2 ? 2 : 1;
      var starHtml = "";
      for (var s = 1; s <= 3; s++) {
        starHtml += '<span class="result-star' + (s <= stars ? " earned" : "") + '">&#9733;</span>';
      }
      var titleText =
        stars === 3
          ? t("Full pott — 3 stjärnor!", "Perfect run — 3 stars!")
          : stars === 2
          ? t("Snyggt jobbat — 2 stjärnor!", "Great job — 2 stars!")
          : t("Banan klarad — 1 stjärna!", "Level complete — 1 star!");
      var accuracyExplain =
        stars === 3
          ? t(
              "3 av 3 rätt på första försöket! I Lixo belönas noggrannhet och eftertanke — inte snabba gissningar.",
              "3 of 3 right on the first try! Lixo rewards accuracy and careful thinking — never rapid guessing."
            )
          : t(
              ft +
                " av 3 rätt på första försöket utan ledtråd. Prova igen för alla 3 stjärnor — precis som i Lixo lönar det sig aldrig att gissa blint!",
              ft +
                " of 3 right on the first try without hints. Replay for all 3 stars — just like in Lixo, blind guessing only yields 1 star!"
            );

      stage.innerHTML =
        '<div class="sampler-result">' +
        '<div class="result-stars" aria-label="' +
        stars +
        ' stars">' +
        starHtml +
        "</div>" +
        "<h3>" +
        titleText +
        "</h3>" +
        "<p>" +
        accuracyExplain +
        "</p>" +
        '<div style="display:flex;justify-content:center;gap:12px;flex-wrap:wrap;">' +
        '<button type="button" class="btn btn-primary" id="sampler-replay-btn">' +
        t("Spela igen", "Play again") +
        "</button>" +
        '<button type="button" class="btn btn-secondary" id="sampler-next-subj-btn">' +
        t("Prova nästa ämne →", "Try next subject →") +
        "</button>" +
        "</div>" +
        "</div>";

      document.getElementById("sampler-replay-btn").addEventListener("click", function () {
        selectSubject(samplerState.subject);
      });
      document.getElementById("sampler-next-subj-btn").addEventListener("click", function () {
        var order = ["math", "english", "flags", "map"];
        var next = order[(order.indexOf(samplerState.subject) + 1) % order.length];
        selectSubject(next);
      });
      return;
    }

    var q = deck[samplerState.qIndex];
    var progressPct = Math.round((samplerState.qIndex / deck.length) * 100);

    var visualHtml = "";
    var choicesHtml = "";

    if (q.type === "clock") {
      visualHtml = '<div class="sampler-visual">' + buildClockSvg() + "</div>";
    }

    if (q.type === "choice" || q.type === "clock") {
      choicesHtml = '<div class="sampler-choices">';
      q.choices.forEach(function (label, idx) {
        choicesHtml +=
          '<button type="button" class="choice-btn" data-choice-idx="' +
          idx +
          '"><span>' +
          label +
          "</span></button>";
      });
      choicesHtml += "</div>";
    } else if (q.type === "flags") {
      choicesHtml = '<div class="sampler-choices">';
      q.flags.forEach(function (iso, idx) {
        choicesHtml +=
          '<button type="button" class="choice-btn flag-choice" data-choice-idx="' +
          idx +
          '" aria-label="Flag option ' +
          (idx + 1) +
          '"><div class="flag-svg-wrap">' +
          FLAG_SVGS[iso] +
          "</div></button>";
      });
      choicesHtml += "</div>";
    } else if (q.type === "map" && window.LIXO_NORDIC_MAP) {
      var m = window.LIXO_NORDIC_MAP;
      var pathsHtml = "";
      Object.keys(m.paths).forEach(function (iso) {
        pathsHtml +=
          '<path class="map-country' +
          (samplerState.hintShown && iso === q.target ? " is-hint" : "") +
          '" data-iso="' +
          iso +
          '" fill-rule="evenodd" d="' +
          m.paths[iso] +
          '"><title>' +
          (COUNTRY_NAMES[iso] ? COUNTRY_NAMES[iso][currentLang] : iso) +
          "</title></path>";
      });
      visualHtml =
        '<div class="sampler-visual"><div class="nordic-map-wrap">' +
        '<svg class="nordic-map-svg" viewBox="0 0 ' +
        m.width +
        " " +
        m.height +
        '" role="group" aria-label="Interactive map">' +
        pathsHtml +
        "</svg></div></div>";
    }

    var feedbackHtml = "";
    if (samplerState.feedback) {
      feedbackHtml =
        '<div class="sampler-feedback ' +
        samplerState.feedback.tone +
        '">' +
        samplerState.feedback.text +
        "</div>";
    }

    stage.innerHTML =
      '<div class="sampler-topbar">' +
      '<div class="sampler-progress-track"><div class="sampler-progress-fill" style="width:' +
      Math.max(10, progressPct) +
      '%"></div></div>' +
      '<span class="sampler-step-pill">' +
      t("Uppgift ", "Question ") +
      (samplerState.qIndex + 1) +
      " / " +
      deck.length +
      "</span>" +
      "</div>" +
      '<div class="sampler-kicker">' +
      t(q.kickerSv, q.kickerEn) +
      "</div>" +
      '<h3 class="sampler-prompt">' +
      t(q.promptSv, q.promptEn) +
      "</h3>" +
      visualHtml +
      choicesHtml +
      '<div class="sampler-footer">' +
      '<button type="button" class="hint-btn" id="sampler-hint-btn">&#128161; ' +
      t("Visa ledtråd", "Show hint") +
      "</button>" +
      feedbackHtml +
      "</div>";

    var hintBtn = document.getElementById("sampler-hint-btn");
    if (hintBtn) {
      hintBtn.addEventListener("click", function () {
        if (samplerState.locked) return;
        samplerState.hintShown = true;
        // Step-1 hint counts conservatively so 3 stars reflect independent mastery
        samplerState.feedback = {
          tone: "tone-hint",
          text: t(q.hintSv, q.hintEn)
        };
        renderSampler();
      });
    }

    stage.querySelectorAll("[data-choice-idx]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        if (samplerState.locked) return;
        var idx = parseInt(btn.getAttribute("data-choice-idx"), 10);
        if (idx === q.answer) {
          samplerState.locked = true;
          btn.classList.add("is-correct");
          if (!samplerState.hadIssueThisQ) {
            samplerState.firstTryCount += 1;
          }
          var progressFill = stage.querySelector(".sampler-progress-fill");
          if (progressFill) {
            progressFill.style.width = Math.round(((samplerState.qIndex + 1) / deck.length) * 100) + "%";
          }
          var fb = stage.querySelector(".sampler-feedback");
          var okMsg = t("Snyggt! Helt rätt!", "Awesome! Spot on!");
          if (fb) {
            fb.className = "sampler-feedback tone-ok";
            fb.textContent = okMsg;
          } else {
            var footer = stage.querySelector(".sampler-footer");
            if (footer) {
              var div = document.createElement("div");
              div.className = "sampler-feedback tone-ok";
              div.textContent = okMsg;
              footer.appendChild(div);
            }
          }
          setTimeout(advanceSamplerQuestion, 800);
        } else {
          samplerState.hadIssueThisQ = true;
          btn.classList.add("is-wrong");
          btn.disabled = true;
          var retryMsg = t(
            "Inte riktigt — ta det lugnt och prova ett annat alternativ!",
            "Not quite — take your time and try another option!"
          );
          var existingFb = stage.querySelector(".sampler-feedback");
          if (existingFb) {
            existingFb.className = "sampler-feedback tone-retry";
            existingFb.textContent = retryMsg;
          } else {
            var ftr = stage.querySelector(".sampler-footer");
            if (ftr) {
              var rdiv = document.createElement("div");
              rdiv.className = "sampler-feedback tone-retry";
              rdiv.textContent = retryMsg;
              ftr.appendChild(rdiv);
            }
          }
        }
      });
    });

    stage.querySelectorAll(".map-country").forEach(function (pathEl) {
      pathEl.addEventListener("click", function () {
        if (samplerState.locked) return;
        var iso = pathEl.getAttribute("data-iso");
        if (iso === q.target) {
          samplerState.locked = true;
          pathEl.classList.remove("is-hint", "is-wrong");
          pathEl.classList.add("is-correct");
          (q.neighbors || []).forEach(function (nIso) {
            var nEl = stage.querySelector('.map-country[data-iso="' + nIso + '"]');
            if (nEl) nEl.classList.add("is-neighbor");
          });
          if (!samplerState.hadIssueThisQ) {
            samplerState.firstTryCount += 1;
          }
          var pFill = stage.querySelector(".sampler-progress-fill");
          if (pFill) {
            pFill.style.width = Math.round(((samplerState.qIndex + 1) / deck.length) * 100) + "%";
          }
          var okText = t(q.neighborTextSv, q.neighborTextEn);
          var fbBox = stage.querySelector(".sampler-feedback");
          if (fbBox) {
            fbBox.className = "sampler-feedback tone-ok";
            fbBox.textContent = okText;
          } else {
            var f = stage.querySelector(".sampler-footer");
            if (f) {
              var d = document.createElement("div");
              d.className = "sampler-feedback tone-ok";
              d.textContent = okText;
              f.appendChild(d);
            }
          }
          setTimeout(advanceSamplerQuestion, 1350);
        } else {
          samplerState.hadIssueThisQ = true;
          pathEl.classList.add("is-wrong");
          var tappedName = COUNTRY_NAMES[iso] ? COUNTRY_NAMES[iso][currentLang] : iso.toUpperCase();
          var wrongMapMsg =
            currentLang === "en"
              ? "That is " + tappedName + " — try another country!"
              : "Det där är " + tappedName + " — försök igen!";
          var mFb = stage.querySelector(".sampler-feedback");
          if (mFb) {
            mFb.className = "sampler-feedback tone-retry";
            mFb.textContent = wrongMapMsg;
          } else {
            var mf = stage.querySelector(".sampler-footer");
            if (mf) {
              var md = document.createElement("div");
              md.className = "sampler-feedback tone-retry";
              md.textContent = wrongMapMsg;
              mf.appendChild(md);
            }
          }
        }
      });
    });
  }

  function advanceSamplerQuestion() {
    var deck = SAMPLER_DECKS[samplerState.subject];
    if (samplerState.qIndex + 1 < deck.length) {
      samplerState.qIndex += 1;
      samplerState.hadIssueThisQ = false;
      samplerState.hintShown = false;
      samplerState.locked = false;
      samplerState.feedback = null;
      renderSampler();
    } else {
      samplerState.finished = true;
      samplerState.locked = false;
      renderSampler();
      var stage = document.getElementById("sampler-stage");
      burstConfetti(stage, ["#ffc800", "#58cc02", "#1cb0f6", "#a855f7"], samplerState.firstTryCount === 3 ? 64 : 28);
    }
  }

  document.querySelectorAll(".sampler-tab").forEach(function (tab) {
    tab.addEventListener("click", function () {
      selectSubject(tab.getAttribute("data-subject"));
    });
  });

  /* ========================================================================
     6. INTERACTIVE PHONE SCREEN SHOWCASE
     ======================================================================== */
  document.querySelectorAll(".screen-option").forEach(function (btn) {
    btn.addEventListener("click", function () {
      var src = btn.getAttribute("data-screen-src");
      var alt =
        currentLang === "en"
          ? btn.getAttribute("data-screen-alt-en") || btn.getAttribute("data-screen-alt") || "Lixo app screenshot"
          : btn.getAttribute("data-screen-alt") || "Lixo appskärm";
      var img = document.getElementById("phone-active-img");
      document.querySelectorAll(".screen-option").forEach(function (b) {
        b.setAttribute("aria-selected", b === btn ? "true" : "false");
      });
      if (img && src && img.getAttribute("src") !== src) {
        img.style.opacity = "0.25";
        setTimeout(function () {
          img.setAttribute("src", src);
          img.setAttribute("alt", alt);
          img.style.opacity = "1";
        }, 110);
      }
    });
  });

  /* ========================================================================
     7. AVATAR & SHAKING CHEST STUDIO (FLITKISTAN)
     ======================================================================== */
  var RARITY_TIERS = [
    {
      key: "common",
      img: "/assets/avatars/cat-base.webp",
      badgeSv: "Vanlig · Start",
      badgeEn: "Common · Starter",
      titleSv: "Äventyrarkatten Lixo",
      titleEn: "Lixo the Explorer Cat",
      descSv: "Alla börjar på noll och låser upp föremål genom läsning, matte, engelska och geografi.",
      descEn: "Every child starts fresh and unlocks gear purely through reading, math, English, and geography."
    },
    {
      key: "uncommon",
      img: "/assets/avatars/cat-uncommon.webp",
      badgeSv: "Ovanlig · 245+ vanliga & ovanliga",
      badgeEn: "Uncommon · Early Campaign Gear",
      titleSv: "Skogsväktarens utrustning",
      titleEn: "Forest Ranger Gear",
      descSv: "Snabba belöningar under de första banorna bygger upp vanan och självförtroendet direkt.",
      descEn: "Frequent early unlocks build momentum and reading confidence right from day one."
    },
    {
      key: "rare",
      img: "/assets/avatars/cat-hero.webp",
      badgeSv: "Sällsynt · Diamantsvärd & solglasögon",
      badgeEn: "Rare · Pixel Shades & Sword",
      titleSv: "Pixelhjältens kombination",
      titleEn: "Pixel Hero Loadout",
      descSv: "10 utrustningsplatser (hatt, ansikte, tröja, svärd, sköld, mantel m.m.) — fritt delade mellan alla figurer.",
      descEn: "10 equipment slots (hat, face, armor, sword, shield, cape & more) shared universally across every character."
    },
    {
      key: "epic",
      img: "/assets/avatars/cat-epic.webp",
      badgeSv: "Episk · Nostalgiska spelhyllningar",
      badgeEn: "Epic · Classic Game Homages",
      titleSv: "Episk Mästarkostym",
      titleEn: "Epic Master Outfit",
      descSv: "Episka föremål droppar ur kistor och när man klarar slutbanans kluriga '?'-bonusutmaning med 3 stjärnor!",
      descEn: "Epic items drop from chests and when mastering end-of-course '?' bonus challenges with 3 stars!"
    },
    {
      key: "legendary",
      img: "/assets/avatars/cat-legendary.webp",
      badgeSv: "Legendarisk · Reliker & gyllene glöd",
      badgeEn: "Legendary · Golden Aura & Relics",
      titleSv: "Legendarisk Kapten med guldgloria",
      titleEn: "Legendary Captain with Golden Glow",
      descSv: "Legendariska föremål lyser med partiklar och låses upp via prestationer, veckostreaks och Flitkistan.",
      descEn: "Legendary items shine with particle effects and unlock via achievements, streaks, and Diligence Chests."
    },
    {
      key: "mythic",
      img: "/assets/avatars/cat-mythic.webp",
      badgeSv: "Mytisk · 3⭐ på en hel ämneskarta",
      badgeEn: "Mythic · 3⭐ Map Mastery Set",
      titleSv: "Kosmisk Mästare (+1000 aura!)",
      titleEn: "Cosmic Map Master",
      descSv: "Högsta sällsyntheten i Lixo — ett komplett 10-delars mytiskt set låses upp när varje bana på en karta når 3 stjärnor!",
      descEn: "Lixo's highest tier — a full 10-piece Mythic set unlocks when every level on a subject map reaches 3 stars!"
    }
  ];

  var CHARACTER_ROSTER = [
    { id: "cat", img: "/assets/avatars/cat-mythic.webp", rarity: "mythic", sv: "Katt · Start", en: "Cat · Starter", descSv: "Kosmisk Katt i full utrustning", descEn: "Cosmic Cat in full gear" },
    { id: "dog", img: "/assets/avatars/dog.webp", rarity: "uncommon", sv: "Hund · 12⭐", en: "Dog · 12⭐", descSv: "Billy — glad expeditionskompis (låses upp vid 12⭐)", descEn: "Billy — cheerful expedition buddy (unlocks at 12⭐)" },
    { id: "fox", img: "/assets/avatars/fox.webp", rarity: "rare", sv: "Räv · 22⭐", en: "Fox · 22⭐", descSv: "Kvick skogsräv (låses upp vid 22⭐)", descEn: "Clever forest fox (unlocks at 22⭐)" },
    { id: "knight", img: "/assets/avatars/knight.webp", rarity: "rare", sv: "Riddare · 35⭐", en: "Knight · 35⭐", descSv: "Modig riddare (låses upp vid 35⭐)", descEn: "Brave knight (unlocks at 35⭐)" },
    { id: "owl", img: "/assets/avatars/owl.webp", rarity: "epic", sv: "Uggla · 50⭐", en: "Owl · 50⭐", descSv: "Klok uggla (låses upp vid 50⭐)", descEn: "Wise owl (unlocks at 50⭐)" },
    { id: "robot", img: "/assets/avatars/robot.webp", rarity: "epic", sv: "Robot · 130⭐", en: "Robot · 130⭐", descSv: "Mekanisk robot med gripklor (låses upp vid 130⭐)", descEn: "Mechanical robot with clamps (unlocks at 130⭐)" },
    { id: "dragon", img: "/assets/avatars/dragon.webp", rarity: "legendary", sv: "Drake · 245⭐", en: "Dragon · 245⭐", descSv: "Eldsprutande drake (låses upp vid 245⭐)", descEn: "Fire dragon (unlocks at 245⭐)" },
    { id: "astronaut", img: "/assets/avatars/astronaut.webp", rarity: "mythic", sv: "Astronaut · 330⭐", en: "Astronaut · 330⭐", descSv: "Astronaut med genomskinlig rymdhjälm (330⭐)", descEn: "Astronaut with translucent helmet bubble (330⭐)" }
  ];

  var chestTierIdx = 0;
  var activeMode = "rarity"; // "rarity" or "character"
  var activeCharacterIdx = 0;

  function renderStudio(popAnim) {
    var pedestal = document.getElementById("avatar-pedestal");
    var pill = document.getElementById("studio-rarity-pill");
    var img = document.getElementById("studio-avatar-img");
    var title = document.getElementById("studio-item-title");
    var desc = document.getElementById("studio-item-desc");
    if (!pedestal || !pill || !img || !title || !desc) return;

    if (activeMode === "rarity") {
      var tier = RARITY_TIERS[chestTierIdx];
      pedestal.setAttribute("data-rarity", tier.key);
      pill.setAttribute("data-rarity", tier.key);
      pill.textContent = t(tier.badgeSv, tier.badgeEn);
      img.setAttribute("src", tier.img);
      title.textContent = t(tier.titleSv, tier.titleEn);
      desc.textContent = t(tier.descSv, tier.descEn);
    } else {
      var ch = CHARACTER_ROSTER[activeCharacterIdx];
      pedestal.setAttribute("data-rarity", ch.rarity);
      pill.setAttribute("data-rarity", ch.rarity);
      pill.textContent = t(ch.sv, ch.en);
      img.setAttribute("src", ch.img);
      title.textContent = t(ch.descSv, ch.descEn);
      desc.textContent = t(
        "Alla 15 figurer delar samma garderob — varje hatt, svärd och mantel passar alla!",
        "All 15 unlockable characters share one universal wardrobe — every hat, sword, and cape fits them all!"
      );
    }

    document.querySelectorAll(".rarity-step-btn").forEach(function (b, idx) {
      b.setAttribute("aria-pressed", activeMode === "rarity" && idx === chestTierIdx ? "true" : "false");
    });
    document.querySelectorAll(".roster-chip").forEach(function (b, idx) {
      b.setAttribute("aria-pressed", activeMode === "character" && idx === activeCharacterIdx ? "true" : "false");
    });

    if (popAnim) {
      img.classList.add("pop");
      setTimeout(function () {
        img.classList.remove("pop");
      }, 280);
    }
  }

  var openChestBtn = document.getElementById("open-chest-btn");
  if (openChestBtn) {
    openChestBtn.addEventListener("click", function () {
      activeMode = "rarity";
      chestTierIdx = (chestTierIdx + 1) % RARITY_TIERS.length;
      if (chestTierIdx === 0) chestTierIdx = 1; // keep cycling exciting upgrades after Common
      renderStudio(true);
      var tier = RARITY_TIERS[chestTierIdx];
      var palette =
        tier.key === "mythic"
          ? ["#fde047", "#f472b6", "#38bdf8", "#a855f7", "#58cc02"]
          : tier.key === "legendary"
          ? ["#fde047", "#f59e0b", "#ffffff"]
          : tier.key === "epic"
          ? ["#c084fc", "#a855f7", "#fde047"]
          : ["#58cc02", "#38bdf8", "#fde047"];
      burstConfetti(openChestBtn, palette, tier.key === "mythic" ? 68 : 34);
    });
  }

  document.querySelectorAll(".rarity-step-btn").forEach(function (btn, idx) {
    btn.addEventListener("click", function () {
      activeMode = "rarity";
      chestTierIdx = idx;
      renderStudio(true);
    });
  });

  document.querySelectorAll(".roster-chip").forEach(function (btn, idx) {
    btn.addEventListener("click", function () {
      activeMode = "character";
      activeCharacterIdx = idx;
      renderStudio(true);
    });
  });

  /* ========================================================================
     8. BILINGUAL SWITCHER INITIALIZATION
     ======================================================================== */
  var langBlocks = document.querySelectorAll("[data-lang-block]");
  var langBtns = document.querySelectorAll("[data-set-lang]");
  var brandSub = document.querySelector("[data-i18n-sub]");

  function applyLang(lang, updateUrl) {
    currentLang = lang === "en" ? "en" : "sv";
    document.documentElement.lang = currentLang;
    document.title =
      currentLang === "en"
        ? "Lixo — Homework Turned Into an Adventure (Swedish Reading, Math & More)"
        : "Lixo – Läxor som barn faktiskt längtar efter";

    if (brandSub) {
      brandSub.textContent = currentLang === "en" ? "Homework as an adventure" : "Läxor som ett äventyr";
    }

    langBlocks.forEach(function (el) {
      el.classList.toggle("is-hidden", el.getAttribute("data-lang-block") !== currentLang);
    });

    langBtns.forEach(function (btn) {
      btn.setAttribute("aria-pressed", btn.getAttribute("data-set-lang") === currentLang ? "true" : "false");
    });

    // Update dynamic i18n text spans and accessibility attributes on shared controls
    document.querySelectorAll("[data-sv][data-en]").forEach(function (el) {
      el.textContent = currentLang === "en" ? el.getAttribute("data-en") : el.getAttribute("data-sv");
    });
    document.querySelectorAll("[data-aria-sv][data-aria-en]").forEach(function (el) {
      el.setAttribute("aria-label", currentLang === "en" ? el.getAttribute("data-aria-en") : el.getAttribute("data-aria-sv"));
    });
    document.querySelectorAll("[data-alt-sv][data-alt-en]").forEach(function (el) {
      el.setAttribute("alt", currentLang === "en" ? el.getAttribute("data-alt-en") : el.getAttribute("data-alt-sv"));
    });

    // Keep /privacy links carrying active language
    document.querySelectorAll("a[data-privacy-link]").forEach(function (a) {
      a.setAttribute("href", "/privacy?lang=" + currentLang);
    });

    try {
      localStorage.setItem("lixo_lang", currentLang);
    } catch (e) {}

    if (updateUrl && window.history && window.history.replaceState) {
      var url = new URL(window.location.href);
      if (currentLang === "en") {
        url.searchParams.set("lang", "en");
      } else {
        url.searchParams.delete("lang");
      }
      window.history.replaceState({}, "", url.toString());
    }

    renderHeroStory();
    renderSampler();
    renderStudio(false);
  }

  langBtns.forEach(function (btn) {
    btn.addEventListener("click", function () {
      applyLang(btn.getAttribute("data-set-lang"), true);
    });
  });

  var urlParams = new URLSearchParams(window.location.search);
  var qLang = urlParams.get("lang");
  var savedLang = null;
  try {
    savedLang = localStorage.getItem("lixo_lang");
  } catch (e) {}

  if (qLang === "en" || qLang === "sv") {
    applyLang(qLang, false);
  } else if (savedLang === "en" || savedLang === "sv") {
    applyLang(savedLang, false);
  } else {
    applyLang("sv", false); // Swedish default as requested
  }
})();
