// 캐릭터 "똑딱이"(동전지갑)와 아이콘. 표정과 몸짓은 mood로 바뀌고 움직임은 style.css에 있다.
(function (root) {
  const line = 'fill="none" stroke="#3b1613" stroke-width="6" stroke-linecap="round" stroke-linejoin="round"';
  const eyes = {
    open: '<g class="blink"><ellipse cx="74" cy="122" rx="9" ry="11" fill="#3b1613"/><ellipse cx="126" cy="122" rx="9" ry="11" fill="#3b1613"/><circle cx="77" cy="118" r="3.5" fill="#fff"/><circle cx="129" cy="118" r="3.5" fill="#fff"/></g>',
    wide: '<g class="blink"><circle cx="72" cy="120" r="15" fill="#fff"/><circle cx="128" cy="120" r="15" fill="#fff"/><circle cx="73" cy="121" r="8" fill="#3b1613"/><circle cx="127" cy="121" r="8" fill="#3b1613"/></g>',
    joy: `<path d="M62 124q12-15 24 0M114 124q12-15 24 0" ${line}/>`,
    puppy: '<circle cx="74" cy="122" r="13" fill="#3b1613"/><circle cx="126" cy="122" r="13" fill="#3b1613"/><circle cx="78" cy="117" r="5" fill="#fff"/><circle cx="130" cy="117" r="5" fill="#fff"/><circle cx="70" cy="127" r="2.5" fill="#fff"/><circle cx="122" cy="127" r="2.5" fill="#fff"/>' + `<path d="M58 104q9-8 18-7M142 104q-9-8-18-7" ${line}/>`,
  };
  const mouths = {
    smile: `<path d="M90 137q10 9 20 0" ${line}/>`,
    oh: '<ellipse cx="100" cy="144" rx="7" ry="8" fill="#3b1613"/>',
    laugh: '<path d="M84 134h32q0 21-16 21t-16-21z" fill="#3b1613"/><path d="M91 150q9-7 18 0-9 8-18 0z" fill="#ff9d8f"/>',
    pout: `<path d="M91 146q9-8 18 0" ${line}/>`,
  };
  const arm = 'fill="none" stroke="#e24e41" stroke-width="15" stroke-linecap="round"';
  const arms = {
    down: `<path class="armL" d="M33 138q-12 10-8 24" ${arm}/><path class="armR" d="M167 138q12 10 8 24" ${arm}/>`,
    up: `<path class="armL" d="M34 130q-20-12-18-38" ${arm}/><path class="armR" d="M166 130q20-12 18-38" ${arm}/>`,
    stop: `<g class="armL"><path d="M40 158q-10 2-14-8" ${arm}/><circle cx="28" cy="142" r="19" fill="#ff8274" stroke="#e24e41" stroke-width="5"/></g><g class="armR"><path d="M160 158q10 2 14-8" ${arm}/><circle cx="172" cy="142" r="19" fill="#ff8274" stroke="#e24e41" stroke-width="5"/></g>`,
  };
  const moods = { calm: ["open", "smile", "down"], stop: ["wide", "oh", "stop"], happy: ["joy", "laugh", "up"], sad: ["puppy", "pout", "down"] };

  function mascot(mood, size = "") {
    const [e, m, a] = moods[mood];
    return `<svg class="mascot ${mood} ${size}" viewBox="0 0 200 206" aria-hidden="true">
      <ellipse class="shade" cx="100" cy="197" rx="56" ry="7" fill="#000" opacity=".13"/>
      <g class="body">
        <path d="M76 180v12M124 180v12" stroke="#e24e41" stroke-width="15" stroke-linecap="round"/>
        ${a === "stop" ? "" : arms[a]}
        <path d="M46 80C14 112 16 186 100 186s86-74 54-106z" fill="#ff6b5c"/>
        <path d="M30 140c2 28 24 46 70 46s68-18 70-46c-8 20-32 30-70 30s-62-10-70-30z" fill="#e24e41" opacity=".45"/>
        <path d="M44 84Q100 40 156 84" fill="#ff6b5c" stroke="#8c2f33" stroke-width="13" stroke-linecap="round"/>
        <path d="M58 72Q80 58 100 57" fill="none" stroke="#fff" stroke-width="4" stroke-linecap="round" opacity=".45"/>
        <circle cx="89" cy="44" r="12" fill="#ffe08a" stroke="#8c2f33" stroke-width="5"/><circle cx="111" cy="44" r="12" fill="#ffe08a" stroke="#8c2f33" stroke-width="5"/>
        <ellipse cx="53" cy="141" rx="10" ry="6.5" fill="#ffb3a6"/><ellipse cx="147" cy="141" rx="10" ry="6.5" fill="#ffb3a6"/>
        ${eyes[e]}${mouths[m]}${a === "stop" ? arms.stop : ""}
      </g></svg>`;
  }

  const paths = {
    home: '<path d="M4 11.5 12 5l8 6.5V19a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 19z"/>',
    records: '<path d="M6 3.5h12v17l-3-2-3 2-3-2-3 2zM9.5 8.5h5M9.5 12.5h5"/>',
    week: '<path d="M5 20v-6M12 20V5M19 20v-9"/>',
    settings: '<path d="M4 7.5h9M18 7.5h2M4 16.5h2M11 16.5h9"/><circle cx="15.5" cy="7.5" r="2.5"/><circle cx="8.5" cy="16.5" r="2.5"/>',
    webtoon: '<circle cx="12" cy="12" r="8.5"/><path d="M9 9.5v.01M14.5 8.5v.01M15 13.5v.01M10 14.5v.01"/>',
    game: '<rect x="3" y="7" width="18" height="11" rx="5.5"/><path d="M8 10.5v4M6 12.5h4M15.5 11.5v.01M17.5 13.5v.01"/>',
    delivery: '<path d="M4 11h16a8 8 0 0 1-16 0zM8 21h8M9 7.5q-1.5-1.5 0-3.5M14 7.5q-1.5-1.5 0-3.5"/>',
    shopping: '<path d="M5.5 8h13l1 12.5h-15zM9 10.5V7a3 3 0 0 1 6 0v3.5"/>',
  };
  const icon = (name) => `<svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths[name]}</svg>`;
  root.Art = { mascot, icon };
})(self);
