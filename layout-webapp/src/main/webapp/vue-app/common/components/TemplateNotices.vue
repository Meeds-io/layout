<!--
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2026 Meeds Association contact@meeds.io
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
-->
<template>
  <div v-if="notices.length" class="layout-template-notices">
    <v-alert
      v-for="notice in notices"
      :key="notice"
      class="layout-template-notice mt-4 mb-0"
      type="info"
      outlined>
      <div class="text-color">{{ notice }}</div>
    </v-alert>
  </div>
</template>
<script>
export default {
  props: {
    siteId: {
      type: [String, Number],
      default: null,
    },
    siteIds: {
      type: Array,
      default: null,
    },
    pageRef: {
      type: String,
      default: null,
    },
    containerId: {
      type: [String, Number],
      default: null,
    },
  },
  data: () => ({
    extensionApp: 'layout-template',
    extensionType: 'notices',
    extensions: [],
    notices: [],
    checkIndex: 0,
  }),
  computed: {
    targets() {
      const siteIds = this.siteIds?.length && this.siteIds || this.siteId && [this.siteId] || [];
      if (siteIds.length) {
        return siteIds.map(siteId => ({siteId: String(siteId)}));
      } else if (this.pageRef) {
        return [{
          pageRef: this.pageRef,
          containerId: this.containerId && String(this.containerId) || null,
        }];
      } else {
        return [];
      }
    },
  },
  watch: {
    targets() {
      this.check();
    },
  },
  created() {
    document.addEventListener(`extension-${this.extensionApp}-${this.extensionType}-updated`, this.refreshExtensions);
    this.refreshExtensions();
  },
  beforeDestroy() {
    document.removeEventListener(`extension-${this.extensionApp}-${this.extensionType}-updated`, this.refreshExtensions);
  },
  methods: {
    refreshExtensions() {
      this.extensions = extensionRegistry.loadExtensions(this.extensionApp, this.extensionType) || [];
      this.check();
    },
    check() {
      // A check answered after a later one started is dropped
      const checkIndex = ++this.checkIndex;
      this.notices = [];
      this.extensions.forEach(extension => this.targets.forEach(target => this.checkTarget(extension, target, checkIndex)));
    },
    async checkTarget(extension, target, checkIndex) {
      let texts;
      try {
        texts = await extension.check(target);
      } catch (e) {
        // A check that fails shows no notice and blocks nothing
        return;
      }
      if (checkIndex !== this.checkIndex) {
        return;
      }
      [texts].flat()
        .filter(text => typeof text === 'string' && text.length && !this.notices.includes(text))
        .forEach(text => this.notices.push(text));
    },
  },
};
</script>
