/**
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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.exoplatform.portal.config.model.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import org.exoplatform.commons.addons.AddOnService;
import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.UserPortalConfigService;
import org.exoplatform.portal.mop.PageType;
import org.exoplatform.portal.mop.QueryResult;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.SiteType;
import org.exoplatform.portal.mop.Utils;
import org.exoplatform.portal.mop.importer.ImportMode;
import org.exoplatform.portal.mop.page.PageContext;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.page.PageState;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.pom.spi.portlet.Portlet;
import org.exoplatform.services.listener.ListenerService;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;

import io.meeds.layout.model.LayoutModel;
import io.meeds.layout.model.PageCreateModel;
import io.meeds.layout.model.PageTemplate;
import io.meeds.layout.model.PermissionUpdateModel;
import io.meeds.layout.model.PortletInstanceContext;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.util.ContainerTemplateUtils;
import io.meeds.layout.util.EntityMapper;
import io.meeds.layout.util.JsonUtils;
import io.meeds.layout.util.LayoutPermissionValidator;
import io.meeds.layout.util.LayoutStorageValidator;
import io.meeds.layout.util.LayoutStyleValidator;
import io.meeds.layout.util.PortletUtils;

import lombok.SneakyThrows;

@Service
public class PageLayoutService {

  /** Broadcast after a page's layout has been persisted (content added/removed/reordered). */
  public static final String     PAGE_UPDATED_EVENT              = "layout.page.updated";

  /** Broadcast after a page's access/edit permissions have been persisted. */
  public static final String     PAGE_PERMISSIONS_UPDATED_EVENT  = "layout.page.permissions.updated";

  /**
   * Broadcast with the acting username and the live page reference after a
   * publication replaced a page's layout, from the editor's publish as from
   * a tool's; never on a draft save, which fires PAGE_UPDATED_EVENT alone
   */
  public static final String     PAGE_PUBLISHED_EVENT            = "layout.page.published";

  /**
   * The message code of a link page address refused because it is neither a
   * path of the site, nor an http(s) URL, nor a mailto: or tel: address
   * ({@link #isLinkAccepted(String)})
   */
  public static final String     LINK_NOT_ACCEPTED               = "page.link.notAccepted";

  /**
   * An email or phone address: its scheme, case apart, directly at the start
   * of the address, then at least one character that is none of those the
   * home page rule refuses (whitespace, control characters, quotes, angle
   * brackets, backtick, dollar, backslash)
   */
  private static final Pattern   MAIL_OR_PHONE_LINK_PATTERN      = Pattern.compile("^(mailto|tel):[^\\s\\p{Cntrl}<>\"'`$\\\\]+$",
                                                                                   Pattern.CASE_INSENSITIVE);

  private static final String    ADDON_CONTAINER_FACTORY_ID      = "addonContainer";

  private static final Log       LOG                             = ExoLogger.getLogger(PageLayoutService.class);

  private static final String    PAGE_NOT_EXISTS_MESSAGE         = "Page with key %s doesn't exist";

  private static final String    PAGE_NOT_ACCESSIBLE_MESSAGE     = "Page with ref %s isn't accessible for user %s";

  private static final String    PAGE_NOT_EDITABLE_MESSAGE       = "Page with ref %s isn't editable for user %s";

  private static final String    PAGE_OUTDATED_ERROR             = "layout.pageOutdatedError";

  @Autowired
  private LayoutService          layoutService;

  @Autowired
  private LayoutAclService       aclService;

  @Autowired
  private ContainerLayoutService containerLayoutService;

  @Autowired
  private PageTemplateService    pageTemplateService;

  @Autowired
  private PortletInstanceService portletInstanceService;

  @Autowired
  private AddOnService           addOnService;

  @Autowired
  private UserPortalConfigService portalConfigService;

  @Autowired
  private ListenerService        listenerService;

  @Autowired
  private PortletService         portletService;

  public List<PageContext> getPages(String siteTypeName,
                                    String siteName,
                                    String pageDisplayName,
                                    int offset,
                                    int limit,
                                    String username) {
    SiteType siteType = null;
    if (StringUtils.isNotBlank(siteTypeName)) {
      siteType = SiteType.valueOf(siteTypeName.toUpperCase());
    }
    QueryResult<PageContext> queryResult = layoutService.findPages(offset, limit, siteType, siteName, null, pageDisplayName);
    List<PageContext> pages = new ArrayList<>();
    queryResult.iterator().forEachRemaining(pages::add);
    return pages.stream()
                .filter(p -> aclService.canViewPage(p.getKey(), username))
                .toList();
  }

  public PageContext getPage(PageKey pageKey, String username) throws ObjectNotFoundException, IllegalAccessException {
    PageContext page = layoutService.getPageContext(pageKey);
    if (page == null) {
      throw new ObjectNotFoundException(String.format(PAGE_NOT_ACCESSIBLE_MESSAGE, pageKey, username));
    } else if (!aclService.canViewPage(pageKey, username)) {
      throw new IllegalAccessException(String.format(PAGE_NOT_ACCESSIBLE_MESSAGE, pageKey, username));
    }
    return page;
  }

  public Application getPageApplicationLayout(PageKey pageKey,
                                              long applicationId,
                                              String username) throws ObjectNotFoundException,
                                                               IllegalAccessException {
    ModelObject page = getPageLayout(pageKey, username);
    Application application = findApplication(page, applicationId);
    if (application == null) {
      throw new ObjectNotFoundException(String.format("Application with id %s wasn't found in page %s",
                                                      applicationId,
                                                      pageKey));
    }
    portletInstanceService.expandPortletPreferences(application, null);
    return application;
  }

  public void impersonateSite(SiteKey siteKey) {
    impersonateSite(siteKey, false);
  }

  /**
   * Makes the windows of a site created from another one hold their own
   * preferences, as their preference plugins generate them.
   *
   * @param siteKey the created site
   * @param copy whether the site is a copy of a live site, a duplicated site,
   *          whose windows keep their own settings
   *          ({@link PortletInstanceContext#COPY_PROPERTY}), rather than a site
   *          made from a template or a template made from a site
   */
  public void impersonateSite(SiteKey siteKey, boolean copy) {
    PortletInstanceContext portletInstanceContext = copy ? new PortletInstanceContext(false,
                                                                                      Map.of(PortletInstanceContext.COPY_PROPERTY,
                                                                                             "true"))
                                                         : null;
    PortalConfig portalConfig = layoutService.getPortalConfig(siteKey);
    impersonateModel(portalConfig.getPortalLayout(), null, portletInstanceContext);
    List<PageContext> pages = layoutService.findPages(siteKey);
    if (CollectionUtils.isNotEmpty(pages)) {
      pages.forEach(page -> impersonatePage(page.getKey(), portletInstanceContext));
    }
  }

  public void impersonatePage(PageKey pageKey) {
    impersonatePage(pageKey, null);
  }

  public ModelObject getPageLayout(PageKey pageKey, String username) throws ObjectNotFoundException, IllegalAccessException {
    return getPageLayout(pageKey, 0, false, username);
  }

  public ModelObject getPageLayout(PageKey pageKey,
                                   long siteId,
                                   String username) throws ObjectNotFoundException,
                                                    IllegalAccessException {
    return getPageLayout(pageKey, siteId, false, username);
  }

  public ModelObject getPageLayout(PageKey pageKey,
                                   long siteId,
                                   boolean impersonate,
                                   String username) throws ObjectNotFoundException,
                                                    IllegalAccessException {
    Container page = getPageLayout(pageKey);
    if (page == null) {
      throw new ObjectNotFoundException(String.format(PAGE_NOT_ACCESSIBLE_MESSAGE, pageKey, username));
    } else if (!aclService.canViewPage(pageKey, username)
               || !aclService.canViewSite(pageKey.getSite(), username)) {
      throw new IllegalAccessException(String.format(PAGE_NOT_ACCESSIBLE_MESSAGE, pageKey, username));
    }
    if (siteId > 0) {
      PortalConfig site = layoutService.getPortalConfig(siteId);
      // A site the caller may not view is refused as one that does not exist,
      // so the answer does not tell the two apart
      if (site == null || !aclService.canViewSite(new SiteKey(site.getType(), site.getName()), username)) {
        throw new ObjectNotFoundException(String.format("Site width id %s not found", siteId));
      }
      Container portalLayout = site.getPortalLayout();
      replacePageBody(portalLayout, page);
      page = portalLayout;
    }
    if (impersonate) {
      impersonateModel(page);
    }
    return filterByPermission(page, username);
  }

  public Page getPageLayout(PageKey pageKey) {
    Page page = layoutService.getPage(pageKey);
    if (page != null) {
      expandAddonContainerChildren(page);
      if (replaceAddonContainerChildren(page)) {
        layoutService.save(page);
        page = layoutService.getPage(pageKey);
      }
    }
    return page;
  }

  @SneakyThrows
  public PageContext createPage(PageCreateModel pageModel, String username) throws ObjectNotFoundException,
                                                                            IllegalAccessException,
                                                                            IllegalArgumentException {
    SiteKey siteKey = new SiteKey(pageModel.getPageSiteType(), pageModel.getPageSiteName());
    PortalConfig portalConfig = layoutService.getPortalConfig(siteKey);
    if (portalConfig == null) {
      throw new ObjectNotFoundException(String.format("Site with key %s doesn't exist", siteKey));
    } else if (!aclService.canEditNavigation(siteKey, username)) {
      throw new IllegalAccessException();
    }
    LayoutPermissionValidator.validateEditPermission(pageModel.getEditPermission(), null, aclService.getGuestsGroup());

    String pageName = pageModel.getPageName() == null ? UUID.randomUUID().toString() :
                                                      pageModel.getPageName() + "_" + UUID.randomUUID();

    Page page = createPageInstance(pageModel.getPageSiteType(),
                                   pageModel.getPageSiteName(),
                                   pageName,
                                   getPageType(pageModel.getPageType()),
                                   pageModel.getPageTemplateId(),
                                   pageModel.getLink());

    page.setName(pageName);
    page.setTitle(pageModel.getPageTitle());
    String[] accessPermissions = pageModel.getAccessPermissions() == null ?
                                                                          portalConfig.getAccessPermissions() :
                                                                          pageModel.getAccessPermissions();
    page.setAccessPermissions(accessPermissions);
    String editPermission = pageModel.getEditPermission() == null ?
                                                                  portalConfig.getEditPermission() :
                                                                  pageModel.getEditPermission();
    page.setEditPermission(editPermission);
    LayoutStyleValidator.validate(page);
    layoutService.save(new PageContext(page.getPageKey(), Utils.toPageState(page)), page);
    listenerService.broadcast(PAGE_UPDATED_EVENT, username, page.getPageKey().format());
    return layoutService.getPageContext(page.getPageKey());
  }

  public PageKey clonePage(PageKey pageKey, String username) throws IllegalAccessException,
                                                             ObjectNotFoundException {
    Page page = getPageLayout(pageKey);
    if (page == null) {
      throw new ObjectNotFoundException(String.format(PAGE_NOT_EXISTS_MESSAGE, pageKey.format()));
    } else if (!aclService.canEditPage(pageKey, username)) {
      throw new IllegalAccessException(String.format(PAGE_NOT_EDITABLE_MESSAGE, pageKey.format(), username));
    }
    // Copy applications into a dedicated application container
    // to seperate lifecycle of original page and cloned page
    // thus generate a dedicated storage identifier for
    // applications and thus a dedicated portlet preferences
    page.resetStorage();
    page.setName(LayoutDraftService.draftPageKey(pageKey, username).getName());
    page.setTitle(page.getTitle() + " Draft " + username);
    // A draft carries no access permission of its own: UserACL falls back to
    // the edit permission copied from the live page, so only the page's
    // editors open the draft, by its address, the REST and the tools alike
    page.setAccessPermissions(null);

    layoutService.save(new PageContext(page.getPageKey(), Utils.toPageState(page)), page);
    return page.getPageKey();
  }

  public void cloneSection(PageKey pageKey, long containerId, String username) throws IllegalAccessException,
                                                                               ObjectNotFoundException {
    Container container = containerLayoutService.findContainer(pageKey, containerId);
    if (container == null) {
      throw new ObjectNotFoundException(String.format(PAGE_NOT_EXISTS_MESSAGE, pageKey.format()));
    } else if (!aclService.canEditPage(pageKey, username)) {
      throw new IllegalAccessException(String.format(PAGE_NOT_EDITABLE_MESSAGE, pageKey.format(), username));
    }
    Page page = getPageLayout(pageKey);
    Container parentContainer = findParentContainer(page, String.valueOf(containerId));
    Container clonedContainer = containerLayoutService.cloneContainer(container, true);
    int containerIndex = parentContainer.getChildren()// NOSONAR
                                        .stream()
                                        .map(ModelObject::getStorageId)
                                        .toList()
                                        .indexOf(container.getStorageId());
    parentContainer.getChildren().add(containerIndex + 1, clonedContainer);
    layoutService.save(new PageContext(page.getPageKey(), Utils.toPageState(page)), page);
  }

  public void updatePageApplicationPreferences(PageKey pageKey,
                                               long applicationId,
                                               List<PortletInstancePreference> preferences,
                                               String username) throws IllegalAccessException, ObjectNotFoundException {
    updatePageApplicationPreferences(pageKey, applicationId, preferences, username, false);

  }

  /**
   * Sets preferences of a window of a page's layout: the given values replace
   * the window's preferences, or are set over them when keepExisting is true,
   * but for its protected preferences, which only the portlet writes: a posted
   * one is refused, a stored one is kept. A preference only an administrator
   * writes accepts from another user its stored value or null alone, and keeps
   * its stored value when the values replace the whole set, unless they send
   * null.
   *
   * @param pageKey the page holding the window
   * @param applicationId the window
   * @param preferences the values to set
   * @param username the user writing them
   * @param keepExisting whether the values are set over the stored ones
   * @throws IllegalAccessException when the user may not edit the page, or may
   *           not set one of the values
   * @throws ObjectNotFoundException when the page or the window doesn't exist
   */
  public void updatePageApplicationPreferences(PageKey pageKey,
                                               long applicationId,
                                               List<PortletInstancePreference> preferences,
                                               String username,
                                               boolean keepExisting) throws IllegalAccessException, ObjectNotFoundException {
    Page page = layoutService.getPage(pageKey);
    if (page == null) {
      throw new ObjectNotFoundException(String.format(PAGE_NOT_EXISTS_MESSAGE, pageKey.format()));
    } else if (!aclService.canEditPage(pageKey, username)) {
      throw new IllegalAccessException(String.format(PAGE_NOT_EDITABLE_MESSAGE, pageKey.format(), username));
    }
    Application application = findApplication(page, applicationId);
    if (application == null) {
      throw new ObjectNotFoundException(String.format("Application with id %s wasn't found in page %s",
                                                      applicationId,
                                                      pageKey));
    }
    String contentId = layoutService.getId(application.getState());
    Portlet portletPreferences =
                               PortletUtils.getPreferencesToSave(preferences,
                                                                 portletService.getProtectedPreferences(contentId),
                                                                 portletService.getReservedPreferences(contentId, username),
                                                                 () -> layoutService.load(application.getState()),
                                                                 keepExisting,
                                                                 applicationId,
                                                                 username);
    layoutService.save(application.getState(), portletPreferences);
    listenerService.broadcast(PAGE_UPDATED_EVENT, username, pageKey.format());
  }

  public PageContext updatePageLayout(String pageRef,
                                      Page page,
                                      boolean publish,
                                      String username) throws IllegalAccessException,
                                                       ObjectNotFoundException {
    return savePageLayout(pageRef, page, publish, false, username);
  }

  /**
   * Saves a page of the site template import or of the space navigation import
   * with the templates of the imported file, as a publication of the page.
   *
   * @param pageRef the key of the page to save
   * @param page the imported page
   * @param username the user running the import
   * @return the {@link PageContext} of the saved page
   * @throws ObjectNotFoundException when the page doesn't exist
   * @throws IllegalAccessException when the user can't edit the page's layout
   * @throws IllegalStateException when the page holds a window or container
   *           storage id that the saved page doesn't hold
   */
  public PageContext importPageLayout(String pageRef,
                                      Page page,
                                      String username) throws IllegalAccessException,
                                                       ObjectNotFoundException {
    return savePageLayout(pageRef, page, true, true, username);
  }

  private PageContext savePageLayout(String pageRef,
                                     Page page,
                                     boolean publish,
                                     boolean imported,
                                     String username) throws IllegalAccessException,
                                                      ObjectNotFoundException {
    // Security and existence check
    PageKey pageKey = PageKey.parse(pageRef);
    Page existingPage = layoutService.getPage(pageKey);
    if (existingPage == null) {
      throw new ObjectNotFoundException(String.format(PAGE_NOT_EXISTS_MESSAGE, pageKey.format()));
    } else if (!aclService.canEditPage(pageKey, username)) {
      throw new IllegalAccessException(String.format(PAGE_NOT_EDITABLE_MESSAGE, pageKey.format(), username));
    }
    // a window to create gets no protected preference, and an administrator
    // preference only as section templates and portlet instances hold it,
    // unless the user is an administrator; a window sent by its storage id
    // keeps its stored preferences
    portletService.stripProtectedPreferences(page.getChildren());
    portletService.stripUnknownAdministratorPreferences(page.getChildren(), username);

    try {
      if (publish) {
        // A publication copies each window it names by storage id, with its
        // preferences, into a new window of the edited page: each one must be
        // held by the edited page or by the editor's own draft of it
        List<ModelObject> publishableElements = getPublishableElements(existingPage, pageKey, username);
        LayoutStorageValidator.validateHeldStorageIds(publishableElements, page.getChildren(), PAGE_OUTDATED_ERROR);
        if (!imported) {
          // Read the stored templates before the storage ids are reset
          ContainerTemplateUtils.setSavedTemplates(publishableElements, page.getChildren());
        }
        // Update Page Layout only without resetting preferences
        page.resetStorage();
      } else {
        // A draft save keeps the windows and containers it names by storage
        // id: each one must already be held by the edited page
        LayoutStorageValidator.validateHeldStorageIds(existingPage.getChildren(), page.getChildren(), PAGE_OUTDATED_ERROR);
        ContainerTemplateUtils.setSavedTemplates(existingPage.getChildren(), page.getChildren());
        // Check Page Layout consistency before saving
        page.checkStorage();
      }
    } catch (ObjectNotFoundException e) {
      LOG.debug("Error while accessing page applications storage information", e);
      throw new IllegalStateException(PAGE_OUTDATED_ERROR);
    }
    LayoutStyleValidator.validate(page);
    existingPage.setChildren(page.getChildren());
    layoutService.save(existingPage);
    listenerService.broadcast(PAGE_UPDATED_EVENT, username, pageKey.format());
    if (publish) {
      listenerService.broadcast(PAGE_PUBLISHED_EVENT, username, pageKey.format());
    }
    return layoutService.getPageContext(existingPage.getPageKey());
  }

  /**
   * Restores a single page's layout to its shipped default, preserving the page's current access
   * and edit permissions (only the layout is reset, not who can see/edit the page).
   *
   * @param pageKey the key of the page to restore
   * @param username the user requesting the restore
   * @return the restored {@link PageContext}
   * @throws ObjectNotFoundException when the page doesn't exist
   * @throws IllegalAccessException when the user can't edit the page's layout
   * @throws IllegalStateException when the page isn't part of any default/product configuration
   */
  public PageContext restorePageLayout(PageKey pageKey, String username) throws ObjectNotFoundException,
                                                                          IllegalAccessException {
    PageContext existingPageContext = layoutService.getPageContext(pageKey);
    if (existingPageContext == null) {
      throw new ObjectNotFoundException(String.format(PAGE_NOT_EXISTS_MESSAGE, pageKey.format()));
    } else if (!aclService.canEditPage(pageKey, username)) {
      throw new IllegalAccessException(String.format(PAGE_NOT_EDITABLE_MESSAGE, pageKey.format(), username));
    }
    PageState previousState = existingPageContext.getState();
    boolean restored = portalConfigService.restorePage(pageKey, ImportMode.RESTORE_DEFAULTS);
    if (!restored) {
      throw new IllegalStateException(String.format("Page %s can't be restored since it isn't a default page",
                                                     pageKey.format()));
    }
    PageContext restoredPageContext = layoutService.getPageContext(pageKey);
    PageState restoredState = restoredPageContext.getState();
    restoredState.setAccessPermissions(previousState.getAccessPermissions());
    restoredState.setEditPermission(previousState.getEditPermission());
    restoredPageContext.setState(restoredState);
    layoutService.save(restoredPageContext);
    listenerService.broadcast(PAGE_UPDATED_EVENT, username, pageKey.format());
    return restoredPageContext;
  }

  /**
   * Changes the address of a link page.
   *
   * @param  pageKey                  the link page
   * @param  link                     the new address: a path of the site, an
   *                                    http(s) URL, as the home page rule
   *                                    accepts one, or a mailto: or tel:
   *                                    address
   * @param  username                 the user changing it
   * @throws ObjectNotFoundException  the page doesn't exist
   * @throws IllegalAccessException   the user cannot edit the page
   * @throws IllegalStateException    the page isn't a link page
   * @throws IllegalArgumentException the address refused
   *                                    ({@link #LINK_NOT_ACCEPTED})
   */
  public void updatePageLink(PageKey pageKey,
                             String link,
                             String username) throws ObjectNotFoundException,
                                              IllegalAccessException,
                                              IllegalStateException,
                                              IllegalArgumentException {
    PageContext pageContext = layoutService.getPageContext(pageKey);
    if (pageContext == null) {
      throw new ObjectNotFoundException(String.format(PAGE_NOT_EXISTS_MESSAGE, pageKey));
    } else if (!aclService.canEditPage(pageKey, username)) {
      throw new IllegalAccessException();
    }
    PageState pageState = pageContext.getState();
    PageType pageType = getPageType(pageState.getType());
    if (pageType != PageType.LINK) {
      throw new IllegalStateException(String.format("Page %s isn't of type 'LINK'", pageKey));
    }
    requireLink(link);
    pageState.setType(pageState.getType());
    pageState.setLink(link);
    pageContext.setState(pageState);
    layoutService.save(pageContext);
  }

  public void updatePagePermissions(PageKey pageKey,
                                    PermissionUpdateModel permissionUpdateModel,
                                    String username) throws ObjectNotFoundException,
                                                     IllegalAccessException {
    PageContext pageContext = layoutService.getPageContext(pageKey);
    if (pageContext == null) {
      throw new ObjectNotFoundException(String.format(PAGE_NOT_EXISTS_MESSAGE, pageKey));
    } else if (!aclService.canEditPage(pageKey, username)) {
      throw new IllegalAccessException();
    }
    PageState pageState = pageContext.getState();
    LayoutPermissionValidator.validateEditPermission(permissionUpdateModel.getEditPermission(),
                                                     pageState.getEditPermission(),
                                                     aclService.getGuestsGroup());
    pageState.setAccessPermissions(permissionUpdateModel.getAccessPermissions());
    pageState.setEditPermission(permissionUpdateModel.getEditPermission());
    layoutService.save(pageContext);
    listenerService.broadcast(PAGE_PERMISSIONS_UPDATED_EVENT, username, pageKey.format());
  }

  public void impersonateModel(ModelObject object) {
    if (object instanceof Container container) {
      ArrayList<ModelObject> children = container.getChildren();
      if (CollectionUtils.isNotEmpty(children)) {
        children.forEach(this::impersonateModel);
      }
    } else if (object instanceof Application application) {
      Portlet preferences = portletInstanceService.getApplicationPortletPreferences(application);
      application.setState(new TransientApplicationState(layoutService.getId(application.getState()), preferences));
    }
  }

  @SneakyThrows
  private Page createPageInstance(String siteType,
                                  String siteName,
                                  String pageName,
                                  PageType pageType,
                                  Long pageTemplateId,
                                  String pageLink) throws IllegalArgumentException {
    return switch (pageType) {
    case PAGE: {
      if (pageTemplateId == null) {
        throw new IllegalArgumentException("pageTemplateId is mandatory");
      }
      PageTemplate pageTemplate = pageTemplateService.getPageTemplate(pageTemplateId);
      if (pageTemplate == null) {
        throw new ObjectNotFoundException("pageTemplate not found");
      }
      if (pageTemplate.isDisabled()) {
        throw new IllegalArgumentException("pageTemplate with designated Id is disabled");
      }
      Page page = new Page(siteType, siteName, pageName);
      LayoutModel templateLayout = JsonUtils.fromJsonString(pageTemplate.getContent(), LayoutModel.class);
      // A template names its windows by content and preferences: a storage id
      // it carries would copy the preferences of that stored window
      templateLayout.resetStorage();
      Page pageLayout = templateLayout.toPage();
      page.setChildren(pageLayout.getChildren());
      ContainerTemplateUtils.setSavedTemplates(Collections.emptyList(), page.getChildren());
      page.resetStorage();
      page.setType(pageType.name());
      yield page;
    }
    case LINK: {
      requireLink(pageLink);
      Page page = new Page(siteType, siteName, pageName);
      page.setLink(pageLink);
      page.setType(pageType.name());
      yield page;
    }
    default:
      // Unreachable but kept in case of behavior changes
      throw new IllegalArgumentException("pageType is mandatory");
    };
  }

  /**
   * @param  existingPage the stored page a publication replaces the layout of
   * @param  pageKey      the key of that page
   * @param  username     the publishing user
   * @return              the root elements of the layouts whose windows a
   *                      publication may copy: the stored page's and, as the
   *                      editor publishes its draft, the draft the user's name
   *                      gives for it when the user may edit that draft
   */
  private List<ModelObject> getPublishableElements(Page existingPage, PageKey pageKey, String username) {
    List<ModelObject> elements = new ArrayList<>();
    if (existingPage.getChildren() != null) {
      elements.addAll(existingPage.getChildren());
    }
    PageKey draftPageKey = LayoutDraftService.draftPageKey(pageKey, username);
    if (aclService.canEditPage(draftPageKey, username)) {
      Page draftPage = layoutService.getPage(draftPageKey);
      if (draftPage != null && draftPage.getChildren() != null) {
        elements.addAll(draftPage.getChildren());
      }
    }
    return elements;
  }

  private PageType getPageType(String pageType) {
    return StringUtils.isBlank(pageType) ? PageType.PAGE : PageType.valueOf(pageType.toUpperCase());
  }

  /**
   * Whether an address can be the one of a link page: a path of the site or an
   * http(s) URL, as the home page rule accepts one
   * ({@link UserPortalConfigService#isValidHomePageUri(String)}), or a mailto:
   * or tel: address. Any other scheme, javascript: and data: included, is
   * refused, as is an address that doesn't start with its scheme (a leading
   * space, tab or newline, which a browser skips, included), whatever the case.
   * The social side menus apply the same rule when they render a link page
   * ({@code io.meeds.social.navigation.plugin.AbstractLayoutSidebarPlugin#isLinkAccepted},
   * a copy, since social does not depend on layout): a change to one is made to
   * the other.
   *
   * @param  link the address to check, may be null
   * @return      true when a link page may hold it
   */
  public static boolean isLinkAccepted(String link) {
    return UserPortalConfigService.isValidHomePageUri(link)
           || link != null
              && link.length() <= UserPortalConfigService.HOME_PAGE_URI_MAX_LENGTH
              && MAIL_OR_PHONE_LINK_PATTERN.matcher(link).matches();
  }

  private static void requireLink(String link) {
    if (!isLinkAccepted(link)) {
      throw new IllegalArgumentException(LINK_NOT_ACCEPTED);
    }
  }

  private void expandAddonContainerChildren(Container container) {
    if (StringUtils.equals(container.getFactoryId(), ADDON_CONTAINER_FACTORY_ID)) {
      List<Application> applications = addOnService.getApplications(container.getName());
      if (CollectionUtils.isNotEmpty(applications)) {
        container.setChildren(new ArrayList<>(applications));
      }
    } else if (container.getChildren() != null) {
      container.getChildren()
               .stream()
               .filter(Objects::nonNull)
               .filter(Container.class::isInstance)
               .map(Container.class::cast)
               .forEach(this::expandAddonContainerChildren);
    }
  }

  private boolean replaceAddonContainerChildren(Container container) {
    ArrayList<ModelObject> subContainers = container.getChildren();
    if (subContainers == null) {
      return false;
    }
    boolean replaced = false;
    LinkedHashMap<Integer, List<Application>> addonContainerChildren = new LinkedHashMap<>();
    for (int i = subContainers.size() - 1; i >= 0; i--) {
      ModelObject modelObject = subContainers.get(i);
      if (modelObject instanceof Container subContainer) {
        if (StringUtils.equals(subContainer.getFactoryId(), ADDON_CONTAINER_FACTORY_ID)) {
          List<Application> applications = addOnService.getApplications(subContainer.getName());
          if (CollectionUtils.isNotEmpty(applications)) {
            addonContainerChildren.put(i, applications);
          }
        } else {
          if (replaceAddonContainerChildren(subContainer)) {
            replaced = true;
          }
        }
      }
    }
    if (!addonContainerChildren.isEmpty()) {
      addonContainerChildren.forEach((index, applications) -> {
        subContainers.remove(index.intValue());
        subContainers.addAll(index, applications);
      });
      container.setChildren(subContainers);
      replaced = true;
    }
    return replaced;
  }

  private ModelObject filterByPermission(ModelObject modelObject, String username) {
    if (modelObject instanceof Application application) {
      return portletInstanceService.getAccessibleApplication(application, username);
    } else if (!aclService.hasAccessPermission(modelObject, username)) {
      return null;
    } else if (modelObject instanceof Container container && CollectionUtils.isNotEmpty(container.getChildren())) {
      container.setChildren(container.getChildren()
                                     .stream()
                                     .map(c -> filterByPermission(c, username))
                                     .filter(Objects::nonNull)
                                     .collect(Collectors.toCollection(ArrayList::new)));
    }
    return modelObject;
  }

  private void impersonatePage(PageKey pageKey, PortletInstanceContext portletInstanceContext) {
    Page page = getPageLayout(pageKey);
    impersonateModel(page, page, portletInstanceContext);
  }

  @SneakyThrows
  private void impersonateModel(ModelObject object, Page page, PortletInstanceContext portletInstanceContext) {
    if (object instanceof Container container
        // Keep the addonContainer reference instead of storing its children
        && !StringUtils.equals(container.getFactoryId(), ADDON_CONTAINER_FACTORY_ID)) {
      ArrayList<ModelObject> children = container.getChildren();
      try {
        containerLayoutService.impersonateContainer(container, page);
      } catch (Exception e) {
        LOG.warn("Error while impersonating container '{}' in page '{}'. Ignore cloning container background image.",
                 container.getStorageId(),
                 page.getStorageId(),
                 e);
      }
      if (CollectionUtils.isNotEmpty(children)) {
        children.forEach(c -> impersonateModel(c, page, portletInstanceContext));
      }
    } else if (object instanceof Application application) {
      ModelStyle cssStyle = object.getCssStyle();
      if (cssStyle != null && StringUtils.isNotBlank(cssStyle.getBackgroundImage())) {
        String clonedBackgroundImageUrl = null;
        try {
          clonedBackgroundImageUrl = containerLayoutService.cloneBackgroundUrl(object, page, cssStyle.getBackgroundImage());
        } finally {
          cssStyle.setBackgroundImage(clonedBackgroundImageUrl);
        }
      }
      Portlet preferences = portletInstanceContext == null ? portletInstanceService.getApplicationPortletPreferences(application)
                                                           : portletInstanceService.getApplicationPortletPreferences(application,
                                                                                                                     portletInstanceContext);
      if (preferences != null && StringUtils.isNotBlank(application.getStorageId())) {
        layoutService.save(application.getState(), preferences);
      }
    }
  }

  private void replacePageBody(Container portalLayout, Container page) {
    if (portalLayout == null || CollectionUtils.isEmpty(portalLayout.getChildren())) {
      return;
    }
    int index = -1;
    ArrayList<ModelObject> children = portalLayout.getChildren();
    for (int i = 0; i < children.size(); i++) {
      ModelObject modelObject = children.get(i);
      if (modelObject instanceof PageBody) {
        index = i;
        break;
      } else if (modelObject instanceof Container container) {
        replacePageBody(container, page);
      }
    }
    if (index >= 0) {
      children.remove(index);
      Container pageLayout = getPageBody(page);
      if (pageLayout == null) {
        pageLayout = page;
      }
      if (pageLayout != null) {
        pageLayout.setTemplate(EntityMapper.PAGE_BODY_TEMPLATE);
        children.add(index, pageLayout);
      } else {
        children.add(index, page);
      }
    }
  }

  private Container getPageBody(ModelObject page) {
    if (page == null || !(page instanceof Container container)) {
      return null;
    } else if (StringUtils.equals(container.getTemplate(), EntityMapper.PAGE_LAYOUT_TEMPLATE)) {
      return container;
    } else if (CollectionUtils.isEmpty(container.getChildren())) {
      return null;
    }
    return container.getChildren()
                    .stream()
                    .map(this::getPageBody)
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);
  }

  private Application findApplication(ModelObject modelObject, long applicationId) {
    if (modelObject == null) {
      return null;
    }
    return switch (modelObject) {
    case Container container -> {
      if (!CollectionUtils.isEmpty(container.getChildren())) {
        yield container.getChildren()
                       .stream()
                       .map(m -> findApplication(m, applicationId))
                       .filter(Objects::nonNull)
                       .findFirst()
                       .orElse(null);
      }
      yield null;
    }
    case Application application -> {
      if (StringUtils.equals(application.getStorageId(), String.valueOf(applicationId))) {
        yield application;
      }
      yield null;
    }
    default -> null;
    };
  }

  private Container findParentContainer(ModelObject modelObject, String containerStorageId) {
    if (modelObject == null) {
      return null;
    }
    return switch (modelObject) {
    case Container container -> {
      if (CollectionUtils.isNotEmpty(container.getChildren())) {
        if (container.getChildren()
                     .stream()
                     .anyMatch(m -> StringUtils.equals(containerStorageId, m.getStorageId()))) {
          yield container;
        } else {
          yield container.getChildren()
                         .stream()
                         .map(m -> findParentContainer(m, containerStorageId))
                         .filter(Objects::nonNull)
                         .findFirst()
                         .orElse(null);
        }
      } else {
        yield null;
      }
    }
    default -> null;
    };
  }

}
