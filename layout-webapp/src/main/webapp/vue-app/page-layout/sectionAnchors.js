/*
 * This file is part of the Meeds project (https://meeds.io/).
 * 
 * Copyright (C) 2026 Meeds Association contact@meeds.io
 * 
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 * 
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
 */

/**
 * Links to a section's anchor: a click scrolls smoothly to the section, which stops just under the top bar, and adds the
 * anchor to the page's address, so that it can be shared. An address opened with an anchor scrolls to it too.
 */

// The sections and their applications load after the page: the section is looked for again until the page settles
const LOAD_TIMEOUT = 10000;
const LOAD_INTERVAL = 200;
const USER_SCROLL_EVENTS = ['wheel', 'touchstart', 'keydown', 'mousedown'];

let installed = false;
let loadTimer = null;

export function installSectionAnchors() {
  if (installed) {
    // A site with its own layout mounts this application twice: for the site and for its page
    return;
  }
  installed = true;
  document.addEventListener('click', handleClick);
  window.addEventListener('popstate', handlePopState);
  scrollOnLoad();
}

function handleClick(event) {
  if (event.defaultPrevented || event.button || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) {
    return;
  }
  const link = event.target?.closest?.('a[href*="#"]');
  // A link set to open in a new tab scrolls too: its section is on this page
  if (!link || !isCurrentPage(link)) {
    return;
  }
  const section = findSection(link.hash);
  if (section) {
    event.preventDefault();
    stopLoadScroll();
    if (window.location.hash !== link.hash) {
      // The position left is kept with its address, for the browser's Back button: the page scrolls inside an element
      const state = {...window.history.state};
      delete state.sectionScrollTop;
      window.history.replaceState({...state, sectionScrollTop: getScrollParent(section)?.scrollTop || 0}, '');
      window.history.pushState(state, '', link.hash);
    }
    scrollToSection(section, 'smooth');
  }
}

function handlePopState(event) {
  // Moving in the history ends the scroll to the anchor the page was opened with
  stopLoadScroll();
  const top = event.state?.sectionScrollTop;
  // The browser scrolls to the section by its id once this event is handled: its position is corrected after it
  window.setTimeout(() => {
    if (Number.isFinite(top)) {
      getScrollParent()?.scrollTo?.({top, behavior: 'auto'});
    } else {
      scrollToHash('auto');
    }
  }, 0);
}

function getScrollParent(section) {
  return section?.closest?.('.site-scroll-parent') || document.querySelector('.site-scroll-parent');
}

function isCurrentPage(link) {
  return link.origin === window.location.origin
    && link.pathname === window.location.pathname
    && link.search === window.location.search;
}

function scrollToHash(behavior) {
  const section = findSection(window.location.hash);
  if (section) {
    scrollToSection(section, behavior);
  }
}

function findSection(hash) {
  const anchor = hash?.substring?.(1)?.toLowerCase?.();
  return anchor && [...document.querySelectorAll('.layout-section[data-anchor]')]
    .find(section => section.dataset.anchor.toLowerCase() === anchor);
}

function scrollToSection(section, behavior) {
  const parent = getScrollParent(section);
  if (!parent) {
    section.scrollIntoView({behavior: getBehavior(behavior)});
    return;
  }
  const top = section.getBoundingClientRect().top - parent.getBoundingClientRect().top + parent.scrollTop;
  parent.scrollTo({
    top: Math.max(0, top - getTopBarHeight(parent)),
    behavior: getBehavior(behavior),
  });
}

function getBehavior(behavior) {
  return window.matchMedia?.('(prefers-reduced-motion: reduce)')?.matches ? 'auto' : behavior;
}

// The height the top bar covers once the page is scrolled: a bar laid over the page, for which the skin sets a scroll
// padding, and one that stays over the sections, below the first when a page has both, none when it scrolls away with them
function getTopBarHeight(parent) {
  // The skin moves a floating bar down once the page is scrolled: it is measured in that state
  const scrolled = document.body.classList.contains('scroll-top');
  document.body.classList.add('scroll-top');
  const scrollPadding = Number.parseFloat(window.getComputedStyle(parent).scrollPaddingTop) || 0;
  const height = scrollPadding + [...parent.querySelectorAll('.layout-banner-top-section')].reduce((max, bar) => {
    const style = window.getComputedStyle(bar);
    return style.position === 'sticky' || style.position === 'fixed' ?
      Math.max(max, bar.offsetHeight + (Number.parseFloat(style.top) || 0))
      : max;
  }, 0);
  document.body.classList.toggle('scroll-top', scrolled);
  return height;
}

function scrollOnLoad() {
  if (!window.location.hash) {
    return;
  }
  const end = Date.now() + LOAD_TIMEOUT;
  USER_SCROLL_EVENTS.forEach(name => window.addEventListener(name, stopLoadScroll, {passive: true}));
  loadTimer = window.setInterval(() => {
    scrollToHash('auto');
    if (Date.now() > end) {
      stopLoadScroll();
    }
  }, LOAD_INTERVAL);
}

function stopLoadScroll() {
  window.clearInterval(loadTimer);
  USER_SCROLL_EVENTS.forEach(name => window.removeEventListener(name, stopLoadScroll));
}
