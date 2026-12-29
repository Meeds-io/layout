/**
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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.listener;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import org.exoplatform.portal.config.UserPortalConfigService;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.pom.spi.portlet.Portlet;
import org.exoplatform.services.listener.Event;
import org.exoplatform.services.listener.ListenerBase;
import org.exoplatform.services.listener.ListenerService;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;

import io.meeds.layout.constant.TopBarMenuPreferences;
import io.meeds.layout.service.LayoutAclService;
import io.meeds.layout.service.LayoutDraftService;
import io.meeds.layout.service.SiteLayoutService;
import io.meeds.layout.service.TopBarMenuCardImageService;

import jakarta.annotation.PostConstruct;

/**
 * Makes the images of the top bar navigation's cards follow their site: put
 * online with its publication, copied to a site made from it, deleted with it.
 * It runs with the event, so that the published page shows the texts and the
 * images of the same version.
 */
@Component
public class TopBarMenuCardImageListener implements ListenerBase<Object, Object> {

  private static final Log           LOG = ExoLogger.getLogger(TopBarMenuCardImageListener.class);

  @Autowired
  private ListenerService            listenerService;

  @Autowired
  private LayoutService              layoutService;

  @Autowired
  private LayoutAclService           aclService;

  @Autowired
  private TopBarMenuCardImageService cardImageService;

  @PostConstruct
  public void init() {
    listenerService.addListener(SiteLayoutService.SITE_PUBLISHED_EVENT, this);
    listenerService.addListener(UserPortalConfigService.SITE_TEMPLATE_INSTANTIATED, this);
    listenerService.addListener(LayoutService.PORTAL_CONFIG_REMOVED, this);
  }

  @Override
  public void onEvent(Event<Object, Object> event) throws Exception {
    try {
      switch (event.getEventName()) {
      case SiteLayoutService.SITE_PUBLISHED_EVENT -> publish((String) event.getSource(), (SiteKey) event.getData());
      case UserPortalConfigService.SITE_TEMPLATE_INSTANTIATED -> copy((SiteKey) event.getSource(), (SiteKey) event.getData());
      default -> cardImageService.deleteSiteImages(((PortalConfig) event.getData()).getId());
      }
    } catch (RuntimeException e) {
      // the site is already published, created or removed
      LOG.warn("The images of the top bar navigation's cards could not follow event {} on {}",
               event.getEventName(),
               event.getData(),
               e);
    }
  }

  private void publish(String username, SiteKey siteKey) {
    PortalConfig site = layoutService.getPortalConfig(siteKey);
    // by its name, as the publication finds the windows it copies: the editor drops its co-editing revision once it has
    // published, and can publish again
    PortalConfig draft = site == null ? null :
                                      layoutService.getPortalConfig(new SiteKey(PortalConfig.DRAFT,
                                                                                LayoutDraftService.draftSiteName(site, username)));
    if (draft == null || !aclService.canEditSite(draft, username)) {
      // published with no draft of this user: the images online stay
      return;
    }
    Set<String> menuNames = new HashSet<>();
    collectMenuNames(site.getPortalLayout(), menuNames);
    cardImageService.publishImages(draft.getId(), site.getId(), menuNames);
  }

  private void copy(SiteKey sourceKey, SiteKey targetKey) {
    PortalConfig source = layoutService.getPortalConfig(sourceKey);
    PortalConfig target = layoutService.getPortalConfig(targetKey);
    if (source != null && target != null) {
      cardImageService.copySiteImages(source.getId(), target.getId());
    }
  }

  private void collectMenuNames(ModelObject element, Set<String> menuNames) {
    if (element instanceof Container container) {
      List<ModelObject> children = container.getChildren();
      if (children != null) {
        children.forEach(child -> collectMenuNames(child, menuNames));
      }
    } else if (element instanceof Application window
               && TopBarMenuPreferences.PORTLET_NAME.equals(StringUtils.substringAfter(StringUtils.defaultString(layoutService.getId(window.getState())),
                                                                                       "/"))) {
      Portlet stored = layoutService.load(window.getState());
      String menuName = stored == null ? null : stored.getValue(TopBarMenuPreferences.MENU_NAME);
      if (TopBarMenuCardImageService.isMenuName(menuName)) {
        menuNames.add(menuName);
      }
    }
  }

}
