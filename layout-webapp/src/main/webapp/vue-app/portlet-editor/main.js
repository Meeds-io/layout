/*
 * This file is part of the Meeds project (https://meeds.io/).
 * 
 * Copyright (C) 2020 - 2024 Meeds Association contact@meeds.io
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

import './initComponents.js';
import '../common-portlets/main.js';

// get overridden components if exists
if (extensionRegistry) {
  const components = extensionRegistry.loadComponents('PortletEditor');
  if (components && components.length > 0) {
    components.forEach(cmp => {
      Vue.component(cmp.componentName, cmp.componentOptions);
    });
  }
}

const appId = 'portletEditor';

//getting language of the PLF
const lang = eXo?.env.portal.language || 'en';

//should expose the locale ressources as REST API
const url = `/layout/i18n/locale.portlet.LayoutEditor?lang=${lang}`;

export function init() {
  // the shared styling inputs (social stylingInputs module) load their own labels: wait for both bundles
  Promise.all([exoi18n.loadLanguageAsync(lang, url), window.stylingInputsI18n]).then(([i18n]) => i18n)
    .then(i18n => {
      // init Vue app when locale ressources are ready
      Vue.createApp({
        template: `<portlet-editor v-if="portletModeResolved" id="${appId}"/>`,
        vuetify: Vue.prototype.vuetifyOptions,
        i18n,
        data: {
          portletInstanceId: null,
          portletInstance: null,
          portletInstanceEmpty: true,
          portletMode: 'view',
          portletModeResolved: false,
        },
        computed: {
          editablePortlet() {
            return this.portletInstance?.editable || false;
          },
        },
        watch: {
          portletInstanceId: {
            immediate: true,
            handler() {
              eXo.env.portal.portletInstanceId = this.portletInstanceId;
            }
          },
          portletMode: {
            immediate: true,
            handler() {
              eXo.env.portal.maximizedPortletMode = this.portletMode;
            }
          },
        },
        created() {
          this.portletInstanceId = this.getQueryParam('id');
          const requestedMode = this.getQueryParam('portletMode') || 'view';
          // Any mode but view renders once the instance is loaded and supports it, else the editor falls back to view
          const waitForInstance = requestedMode !== 'view';
          this.portletModeResolved = !waitForInstance;
          if (waitForInstance) {
            // The editor stays unrendered until the instance is loaded: show the top bar loading meanwhile
            document.dispatchEvent(new CustomEvent('displayTopBarLoading'));
          }
          this.$portletInstanceService.getPortletInstance(this.portletInstanceId)
            .then(data => {
              this.portletInstance = data;
              if (data?.supportedModes?.includes?.(requestedMode)) {
                this.portletMode = requestedMode;
              }
            })
            .finally(() => {
              this.portletModeResolved = true;
              if (waitForInstance) {
                document.dispatchEvent(new CustomEvent('hideTopBarLoading'));
              }
              this.$applicationLoaded();
            });
        },
        methods: {
          getQueryParam(paramName) {
            const uri = window.location.search.substring(1);
            const params = new URLSearchParams(uri);
            return params.get(paramName);
          },
        },
      }, `#${appId}`, 'Portlet Editor');
    });
}
