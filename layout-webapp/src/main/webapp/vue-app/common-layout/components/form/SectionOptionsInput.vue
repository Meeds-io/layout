<!--

 This file is part of the Meeds project (https://meeds.io/).

 Copyright (C) 2026 Meeds Association contact@meeds.io

 This program is free software; you can redistribute it and/or
 modify it under the terms of the GNU Lesser General Public
 License as published by the Free Software Foundation; either
 version 3 of the License, or (at your option) any later version.
 This program is distributed in the hope that it will be useful,
 but WITHOUT ANY WARRANTY; without even the implied warranty of
 MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 Lesser General Public License for more details.

 You should have received a copy of the GNU Lesser General Public License
 along with this program; if not, write to the Free Software Foundation,
 Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.

-->
<template>
  <div>
    <template v-if="!columnsKept">
      <div class="mt-2">
        {{ $t('layout.section.mobileOrder') }}
      </div>
      <v-radio-group
        id="sectionMobileOrder"
        :value="value.mobileOrder || 'SITE_DEFAULT'"
        :aria-label="$t('layout.section.mobileOrder')"
        :hint="$t(severalRows ? 'layout.section.mobileOrder.rowsHint' : 'layout.section.mobileOrder.hint')"
        class="mt-2"
        persistent-hint
        row
        @change="update({mobileOrder: $event === 'SITE_DEFAULT' ? null : $event})">
        <v-radio
          v-for="order in ['SITE_DEFAULT', 'NATURAL', 'REVERSED']"
          :key="order"
          :value="order"
          :label="$t(`layout.section.mobileOrder.${order}`)" />
      </v-radio-group>
    </template>
    <div class="mt-4">
      {{ $t('layout.section.anchor') }}
    </div>
    <v-text-field
      id="sectionAnchor"
      :value="value.anchor"
      :aria-label="$t('layout.section.anchor')"
      :error-messages="anchorError"
      :hint="$t('layout.section.anchor.hint', {0: value.anchor || 'my-section'})"
      class="pt-0 mt-2"
      maxlength="64"
      persistent-hint
      outlined
      dense
      @input="update({anchor: $event && $event.trim() || null})" />
    <div class="mt-4">
      {{ $t('layout.section.topbarStyle') }}
    </div>
    <v-radio-group
      id="sectionTopbarStyle"
      :value="value.topbarStyle || 'LIGHT'"
      :aria-label="$t('layout.section.topbarStyle')"
      :hint="$t('layout.section.topbarStyle.hint')"
      class="mt-2"
      persistent-hint
      row
      @change="update({topbarStyle: $event === 'LIGHT' ? null : $event})">
      <v-radio
        v-for="style in ['LIGHT', 'DARK', 'BRAND']"
        :key="style"
        :value="style"
        :label="$t(`layout.section.topbarStyle.${style}`)" />
    </v-radio-group>
    <div class="mt-4">
      {{ $t('layout.section.decoration') }}
    </div>
    <v-radio-group
      id="sectionDecoration"
      :value="value.decoration || 'NONE'"
      :aria-label="$t('layout.section.decoration')"
      :hint="$t('layout.section.decoration.hint')"
      class="mt-2"
      persistent-hint
      row
      @change="updateDecoration">
      <v-radio
        v-for="decoration in ['NONE', 'CIRCLES', 'STAINS']"
        :key="decoration"
        :value="decoration"
        :label="$t(`layout.section.decoration.${decoration}`)" />
    </v-radio-group>
    <template v-if="value.decoration">
      <div id="sectionDecorationColor" class="mt-4">
        <color-picker
          :value="value.decorationColor || defaultDecorationColor"
          :label="$t('layout.section.decorationColor')"
          @input="update({decorationColor: $event})" />
      </div>
      <div class="mt-4">
        {{ $t('layout.section.decorationPosition') }}
      </div>
      <v-radio-group
        id="sectionDecorationPosition"
        :value="value.decorationPosition || 'TOP_RIGHT'"
        :aria-label="$t('layout.section.decorationPosition')"
        class="mt-2"
        row
        @change="update({decorationPosition: $event})">
        <v-radio
          v-for="position in ['TOP_RIGHT', 'BOTTOM_LEFT', 'BOTH']"
          :key="position"
          :value="position"
          :label="$t(`layout.section.decorationPosition.${position}`)" />
      </v-radio-group>
    </template>
  </div>
</template>
<script>
export default {
  props: {
    // The section edited
    value: {
      type: Object,
      default: null,
    },
    // The anchors the other sections of the page have
    usedAnchors: {
      type: Array,
      default: () => [],
    },
    // Whether the section has several rows: Reversed starts from the last cell of the last row
    severalRows: {
      type: Boolean,
      default: false,
    },
    // Whether the section keeps its own arrangement on mobile, or is hidden there: no order to choose
    columnsKept: {
      type: Boolean,
      default: false,
    },
  },
  data: () => ({
    defaultDecorationColor: '#E4EDF8FF',
  }),
  computed: {
    anchorError() {
      const anchor = this.value.anchor;
      if (!anchor) {
        return null;
      } else if (!/^[A-Za-z0-9-]+$/.test(anchor) || anchor.toLowerCase() === 'cookie-settings') {
        return this.$t('layout.section.invalidAnchor');
      } else if (this.usedAnchors.some(usedAnchor => usedAnchor.toLowerCase() === anchor.toLowerCase())) {
        return this.$t('layout.section.anchorAlreadyUsed');
      }
      return null;
    },
  },
  watch: {
    anchorError: {
      immediate: true,
      handler() {
        this.$emit('valid', !this.anchorError);
      },
    },
  },
  methods: {
    update(options) {
      // In place: the margin and background inputs of the drawer keep the section they were created with, and give it back
      Object.keys(options).forEach(option => this.$set(this.value, option, options[option]));
      this.$emit('input', this.value);
    },
    updateDecoration(decoration) {
      this.update(decoration !== 'NONE' && {
        decoration,
        decorationColor: this.value.decorationColor || this.defaultDecorationColor,
        decorationPosition: this.value.decorationPosition || 'TOP_RIGHT',
      } || {
        decoration: null,
        decorationColor: null,
        decorationPosition: null,
      });
    },
  },
};
</script>
