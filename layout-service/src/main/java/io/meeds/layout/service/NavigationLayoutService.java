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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.commons.utils.ExpressionUtil;
import org.exoplatform.portal.application.PortalRequestHandler;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.SiteType;
import org.exoplatform.portal.mop.State;
import org.exoplatform.portal.mop.Visibility;
import org.exoplatform.portal.mop.navigation.NodeContext;
import org.exoplatform.portal.mop.navigation.NodeData;
import org.exoplatform.portal.mop.navigation.NodeState;
import org.exoplatform.portal.mop.page.PageContext;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.page.PageState;
import org.exoplatform.portal.mop.service.DescriptionService;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.mop.service.NavigationService;
import org.exoplatform.services.listener.ListenerService;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;
import org.exoplatform.services.resources.LocaleConfig;
import org.exoplatform.services.resources.LocaleConfigService;
import org.exoplatform.services.resources.ResourceBundleManager;
import org.exoplatform.web.WebAppController;
import org.exoplatform.web.controller.QualifiedName;
import org.exoplatform.web.controller.router.Router;

import io.meeds.common.ContainerTransactional;
import io.meeds.layout.model.NavigationCreateModel;
import io.meeds.layout.model.NavigationItemUpdate;
import io.meeds.layout.model.NavigationUpdateModel;
import io.meeds.layout.model.NodeLabel;
import io.meeds.layout.model.NodeSchedule;
import io.meeds.layout.model.PageCreateModel;
import io.meeds.layout.model.PermissionUpdateModel;
import io.meeds.portal.web.handler.PortalTemplateRequestHandler;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

@Service
public class NavigationLayoutService {

  /**
   * Broadcast when a page stops being reachable through any navigation node,
   * while the page itself still exists. Deliberately NOT
   * {@link LayoutService#PAGE_REMOVED}: that event means the page's own data
   * is gone, and a listener acting on it is entitled to clean up everything
   * attached to the page — which would destroy live data here.
   */
  public static final String             PAGE_UNREACHABLE_EVENT              = "layout.page.unreachable";

  public static final String             NODE_NAME_NOT_ACCEPTED              = "navigation.nodeName.notAccepted";

  public static final String             NODE_MOVE_NOT_ACCEPTED              = "navigation.move.notAccepted";

  public static final String             SCHEDULE_END_BEFORE_START           = "end schedule date must be after start schedule date";

  public static final String             SCHEDULE_START_PAST                 = "start schedule date must be after current date";

  public static final String             SCHEDULE_ON_HIDDEN_NODE             = "navigation.schedule.hiddenNode";

  public static final String             SCHEDULE_INCOMPLETE                 = "navigation.schedule.incomplete";

  public static final String             ICON_COLOR_NOT_ACCEPTED             = "navigation.iconColor.notAccepted";

  public static final String             DESCRIPTION_TOO_LONG                = "navigation.description.tooLong";

  /** The size of the localized store's description column */
  public static final int                MAX_DESCRIPTION_LENGTH              = 200;

  public static final String             PARENT_NODE_NOT_FOUND_MESSAGE       = "Parent node with id %s doesn't exist";

  public static final String             NODE_NOT_FOUND_MESSAGE              = "Node with id %s doesn't exist";

  public static final String             PAGE_NOT_FOUND_MESSAGE              = "Page with key %s doesn't exist";

  private static final Log               LOG                                 = ExoLogger.getExoLogger(NavigationLayoutService.class);

  /** Seconds the stop waits for a deletion that is running */
  private static final long              STOP_TIMEOUT                        = 10;

  /**
   * The nodes deleted with a delay, not yet deleted, by id, with the user who
   * deleted each. Written by the request threads and by the delayed deletion:
   * whichever removes an entry first owns it.
   */
  private static final Map<Long, String> QUEUE                               = new ConcurrentHashMap<>();

  private ScheduledExecutorService       scheduledExecutor;

  private static final Pattern           NODE_NAME_PATTERN                   = Pattern.compile("^[a-zA-Z0-9_-]{1,200}$");

  private static final Pattern           ICON_COLOR_PATTERN                  =
                                                            Pattern.compile("^#([0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$");

  @Autowired
  private NavigationService              navigationService;

  @Autowired
  private LayoutService                  layoutService;

  @Autowired
  private ListenerService                listenerService;

  @Autowired
  private PageLayoutService              pageLayoutService;

  @Autowired
  private ResourceBundleManager          resourceBundleManager;

  @Autowired
  private LocaleConfigService            localeConfigService;

  @Autowired
  private DescriptionService             descriptionService;

  @Autowired
  private LayoutAclService               aclService;

  @Autowired
  private WebAppController               webController;

  /**
   * Creates a navigation node, pointing at the page the caller names when
   * there is one: a page the caller may not view is refused as a page that
   * does not exist, so the answer does not tell whether its key exists.
   *
   * @param  nodeModel                the node
   * @param  username                 the user creating it
   * @return                          the created node
   * @throws ObjectNotFoundException  parent or referenced page absent, the
   *                                    page being one the user may not view
   * @throws IllegalAccessException   the user cannot edit the site's
   *                                    navigation
   * @throws IllegalArgumentException the schedule refused
   */
  public NodeData createNode(NavigationCreateModel nodeModel,
                             String username) throws ObjectNotFoundException,
                                              IllegalAccessException,
                                              IllegalArgumentException {
    return createNode(nodeModel, username, true);
  }

  private NodeData createNode(NavigationCreateModel nodeModel,
                              String username,
                              boolean pageChosenByCaller) throws ObjectNotFoundException,
                                                          IllegalAccessException {
    NodeData parentNodeData = navigationService.getNodeById(nodeModel.getParentNodeId());
    if (parentNodeData == null) {
      throw new ObjectNotFoundException(String.format(PARENT_NODE_NOT_FOUND_MESSAGE, nodeModel.getParentNodeId()));
    } else if (!aclService.canEditNavigation(parentNodeData.getSiteKey(), username)) {
      throw new IllegalAccessException();
    }

    checkDescriptions(nodeModel.getDescriptions());
    NodeState nodeState = buildNodeState(nodeModel.getNodeLabel(),
                                         nodeModel.getIcon(),
                                         toIconColor(nodeModel.getIconColor()),
                                         pageChosenByCaller ? getViewablePageKey(nodeModel.getPageRef(), null, username) :
                                                            getPageKey(nodeModel.getPageRef()),
                                         nodeModel.getTarget(),
                                         nodeModel.isVisible(),
                                         nodeModel.isDraft(),
                                         nodeModel.isScheduled(),
                                         nodeModel.getStartScheduleDate(),
                                         nodeModel.getEndScheduleDate(),
                                         nodeModel.isPasteMode());
    NodeData nodeData = storeNode(nodeModel, nodeState);
    completeNode(nodeData, nodeModel, nodeState, username);
    return navigationService.getNodeById(Long.parseLong(nodeData.getId()));
  }

  /**
   * The node write itself, without its labels and events
   */
  private NodeData storeNode(NavigationCreateModel nodeModel, NodeState nodeState) {
    NodeData[] nodeDatas = navigationService.createNode(nodeModel.getParentNodeId(),
                                                        nodeModel.getPreviousNodeId(),
                                                        nodeModel.getNodeId(),
                                                        nodeState);
    if (nodeDatas == null || nodeDatas.length < 2) {
      throw new IllegalStateException("Missing created node");
    }
    return nodeDatas[1];
  }

  /**
   * What follows a node write: its labels, and the page it makes reachable
   */
  private void completeNode(NodeData nodeData, NavigationCreateModel nodeModel, NodeState nodeState, String username) {
    saveNodeTranslations(nodeData.getId(), mergeTranslations(null, nodeModel.getLabels(), nodeModel.getDescriptions()));

    // A page becomes reachable — hence searchable — the moment a node starts
    // pointing at it, and this is the only navigation operation that does so
    // without any other event firing. Without this, a page whose content
    // blocks were unindexed when their last node was deleted would stay out
    // of the search index for good once a new node points at it again, and a
    // page indexed while it had no node at all would keep an empty pagePath.
    // Draft nodes are skipped: the connector doesn't index draft pages.
    if (nodeState.getPageRef() != null && !nodeModel.isDraft()) {
      broadcastPageUpdated(nodeState.getPageRef(), username);
    }
  }

  /**
   * Creates a navigation item for a caller outside the navigation drawer, a
   * tool or an API, with the page it points to when one is to be created.
   * The name is checked here and never in {@link #createNode}, which keeps
   * passing the platform's own draft and imported names through: the
   * drawer's character class, no draft marker, unique among the parent's
   * stored children, hidden and draft ones included. The item is appended
   * after the parent's last child when no previous node is named. The page
   * is created first, in the parent's site, then the node: a node failure
   * removes the page, and a node whose labels then failed is removed, by the
   * id its write returned, before it; a second write each, no atomicity. A
   * node write that throws is taken as having written nothing: this method
   * never looks a node up by name, which cannot tell its own from one
   * another caller wrote under that name meanwhile.
   *
   * @param  nodeModel                the item, its pageRef set here when a
   *                                    page model is given
   * @param  pageModel                the page to create, null for an item
   *                                    pointing at an existing page or none
   * @param  username                 the user creating the item
   * @return                          the created node
   * @throws ObjectNotFoundException  parent, page template or referenced page
   *                                    absent, the page being one the user may
   *                                    not view
   * @throws IllegalAccessException   the user cannot edit the site's
   *                                    navigation
   * @throws IllegalArgumentException the name refused
   *                                    ({@link #NODE_NAME_NOT_ACCEPTED}), the
   *                                    schedule refused, both checked before
   *                                    the page is created, or the page model
   */
  public NodeData createNodeWithPage(NavigationCreateModel nodeModel,
                                     PageCreateModel pageModel,
                                     String username) throws ObjectNotFoundException,
                                                      IllegalAccessException {
    NodeData parentNodeData = navigationService.getNodeById(nodeModel.getParentNodeId());
    if (parentNodeData == null) {
      throw new ObjectNotFoundException(String.format(PARENT_NODE_NOT_FOUND_MESSAGE, nodeModel.getParentNodeId()));
    } else if (!aclService.canEditNavigation(parentNodeData.getSiteKey(), username)) {
      throw new IllegalAccessException();
    }
    SiteKey siteKey = parentNodeData.getSiteKey();
    NodeContext<NodeContext<Object>> parent = findNodeById(navigationService.loadNode(siteKey), parentNodeData.getId());
    requireNodeName(parent, nodeModel.getNodeId());
    checkDescriptions(nodeModel.getDescriptions());
    String iconColor = toIconColor(nodeModel.getIconColor());
    if (nodeModel.isScheduled()) {
      requireSchedule(nodeModel.getStartScheduleDate(), nodeModel.getEndScheduleDate(), nodeModel.isVisible());
    }
    if (nodeModel.getPreviousNodeId() == null && parent != null && parent.getNodeCount() > 0) {
      nodeModel.setPreviousNodeId(Long.parseLong(parent.get(parent.getNodeCount() - 1).getId()));
    }
    PageKey pageKey = null;
    if (pageModel != null) {
      pageModel.setPageSiteType(siteKey.getTypeName());
      pageModel.setPageSiteName(siteKey.getName());
      pageKey = pageLayoutService.createPage(pageModel, username).getKey();
      nodeModel.setPageRef(pageKey.format());
    }
    NodeData nodeData = null;
    try {
      NodeState nodeState = buildNodeState(nodeModel.getNodeLabel(),
                                           nodeModel.getIcon(),
                                           iconColor,
                                           pageModel == null ? getViewablePageKey(nodeModel.getPageRef(), null, username) :
                                                             getPageKey(nodeModel.getPageRef()),
                                           nodeModel.getTarget(),
                                           nodeModel.isVisible(),
                                           false,
                                           nodeModel.isScheduled(),
                                           nodeModel.getStartScheduleDate(),
                                           nodeModel.getEndScheduleDate(),
                                           false);
      nodeData = storeNode(nodeModel, nodeState);
      completeNode(nodeData, nodeModel, nodeState, username);
      return navigationService.getNodeById(Long.parseLong(nodeData.getId()));
    } catch (Exception e) {
      if (nodeData != null) {
        removeNodeLeftBehind(Long.parseLong(nodeData.getId()));
      }
      if (pageKey != null) {
        removePageLeftBehind(pageKey);
      }
      throw e;
    }
  }

  /**
   * The site's top menu lists the items under the first root item it keeps,
   * and nothing while that item has no items the viewer sees under it, so
   * a new item goes under that first item by default. The menu's skip of an
   * item whose page the viewer cannot read depends on the viewer and is not
   * applied here.
   *
   * @param  siteKey the site
   * @return         the id of the navigation root's first child the top menu
   *                 keeps: one with items under it, whatever its visibility, or
   *                 one displayed, or scheduled with a window that holds the
   *                 present time; the root's when there is none, null when the
   *                 site has no navigation
   */
  public Long getDefaultParentNodeId(SiteKey siteKey) {
    NodeContext<NodeContext<Object>> root = navigationService.loadNode(siteKey);
    if (root == null) {
      return null;
    }
    long now = System.currentTimeMillis();
    int count = root.getNodeCount();
    for (int i = 0; i < count; i++) {
      NodeContext<NodeContext<Object>> child = root.get(i);
      if (child.getNodeCount() > 0 || isDisplayedAt(child.getState(), now)) {
        return Long.parseLong(child.getId());
      }
    }
    return Long.parseLong(root.getId());
  }

  /**
   * @param  nodeId                  the node
   * @param  username                the user about to change it
   * @return                         the node, whatever the user's view right
   *                                 on its page
   * @throws ObjectNotFoundException the node is absent
   * @throws IllegalAccessException  the user cannot edit the site's navigation
   */
  public NodeData getEditableNode(long nodeId, String username) throws ObjectNotFoundException, IllegalAccessException {
    NodeData nodeData = navigationService.getNodeById(nodeId);
    if (nodeData == null) {
      throw new ObjectNotFoundException(String.format(NODE_NOT_FOUND_MESSAGE, nodeId));
    } else if (!aclService.canEditNavigation(nodeData.getSiteKey(), username)) {
      throw new IllegalAccessException();
    }
    return nodeData;
  }

  public NodeData createDraftNode(Long nodeId, String username) throws ObjectNotFoundException,
                                                                IllegalAccessException {
    return createDraftNode(nodeId, username, username);
  }

  /**
   * Creates the draft node of a user, or points it at a new clone of the
   * page when it exists, for a caller whose own rights are the ones checked:
   * to view the node, to write its page and, when the draft node is created,
   * to edit the site's navigation.
   *
   * @param  nodeId                  the navigation node of the live page
   * @param  ownerUsername           the user the draft node and page are
   *                                   named for
   * @param  username                the caller
   * @return                         the draft node
   * @throws ObjectNotFoundException when the node or its page does not exist
   * @throws IllegalAccessException  when the caller lacks one of those rights
   */
  public NodeData createDraftNode(Long nodeId, String ownerUsername, String username) throws ObjectNotFoundException,
                                                                                      IllegalAccessException {
    NodeData node = getNode(nodeId, username);
    PageKey clonedPageKey = pageLayoutService.clonePage(node.getState().getPageRef(), ownerUsername, username);

    String clonedNodeName = node.getName() + "_draft_" + ownerUsername;
    NodeContext<NodeContext<Object>> parentNode = navigationService.loadNode(node.getSiteKey());
    NodeContext<NodeContext<Object>> clonedNode = findNode(parentNode, clonedNodeName);
    if (clonedNode == null) {
      return createNode(new NavigationCreateModel(Long.parseLong(node.getParentId()),
                                                  null,
                                                  clonedNodeName,
                                                  clonedNodeName,
                                                  false,
                                                  false,
                                                  true,
                                                  null,
                                                  null,
                                                  clonedPageKey.format(),
                                                  null,
                                                  false,
                                                  null,
                                                  getNodeLabels(nodeId, username).getLabels()),
                        username,
                        false);
    } else {
      NodeState state = clonedNode.getState().builder().pageRef(clonedPageKey).build();
      navigationService.updateNode(Long.parseLong(clonedNode.getId()), state);
      return navigationService.getNodeById(Long.parseLong(clonedNode.getId()));
    }
  }

  /**
   * Updates a navigation node. A page the node does not point at yet takes
   * the right to view it: a page the user may not view is refused as a page
   * that does not exist, so the answer does not tell whether its key exists.
   * The page the node already points at is kept whatever the user's view
   * right, as it is not chosen by this update.
   *
   * @param  nodeId                   the node
   * @param  nodeModel                what to write
   * @param  username                 the user changing it
   * @throws ObjectNotFoundException  node or referenced page absent, the page
   *                                    being one the user may not view
   * @throws IllegalAccessException   the user cannot edit the site's
   *                                    navigation
   * @throws IllegalArgumentException the schedule refused
   */
  public void updateNode(long nodeId,
                         NavigationUpdateModel nodeModel,
                         String username) throws ObjectNotFoundException,
                                          IllegalAccessException,
                                          IllegalArgumentException {
    NodeData nodeData = navigationService.getNodeById(nodeId);
    if (nodeData == null) {
      throw new ObjectNotFoundException(String.format(NODE_NOT_FOUND_MESSAGE, nodeId));
    } else if (!aclService.canEditNavigation(nodeData.getSiteKey(), username)) {
      throw new IllegalAccessException();
    }

    checkDescriptions(nodeModel.getDescriptions());
    NodeState storedState = nodeData.getState() == null ? NodeState.INITIAL : nodeData.getState();
    String iconColor = nodeModel.getIconColor() == null ? storedState.getIconColor() : toIconColor(nodeModel.getIconColor());
    // Names left untouched keep the stored label, a bundle key included: the
    // label sent is the one resolved for the user's language
    String label = nodeModel.getLabels() == null ? storedState.getLabel() : nodeModel.getNodeLabel();
    NodeState nodeState = buildNodeState(label,
                                         nodeModel.getIcon(),
                                         iconColor,
                                         getViewablePageKey(nodeModel.getPageRef(), storedState.getPageRef(), username),
                                         nodeModel.getTarget(),
                                         nodeModel.isVisible(),
                                         false,
                                         nodeModel.isScheduled(),
                                         nodeModel.getStartScheduleDate(),
                                         nodeModel.getEndScheduleDate(),
                                         false);
    Map<Locale, State> translations = null;
    if (nodeModel.getLabels() != null || nodeModel.getDescriptions() != null) {
      translations = mergeTranslations(descriptionService.getDescriptions(nodeData.getId()),
                                       nodeModel.getLabels(),
                                       nodeModel.getDescriptions());
    }
    writeNodeState(nodeData, nodeState, translations, username);
  }

  /**
   * Changes on a navigation item what a caller outside the navigation drawer
   * was given and keeps every other stored value, the schedule a drawer
   * re-picks included: the node state is merged over the stored one and the
   * translations over the raw stored descriptions, never over the labels
   * {@link #getNodeLabels} synthesizes from the navigation bundle, so a
   * bundle-keyed node keeps its key unless a label is given. The item's page
   * steps come first and the node last, each step's inverse run on a later
   * failure: a page created from the model, the LINK page's link, the page's
   * permissions merged over its current ones; a second write each, no
   * atomicity.
   *
   * @param  nodeId                   the item
   * @param  update                   what to change
   * @param  username                 the user changing it
   * @return                          the node as stored
   * @throws ObjectNotFoundException  node, page or template absent, the page
   *                                    being one the user may not view
   * @throws IllegalAccessException   the user cannot edit the site's
   *                                    navigation, or the page whose link or
   *                                    permissions change
   * @throws IllegalArgumentException the schedule refused
   */
  public NodeData updateNodeAndPagePermissions(long nodeId, // NOSONAR
                                               NavigationItemUpdate update,
                                               String username) throws ObjectNotFoundException,
                                                                IllegalAccessException {
    NodeData nodeData = getEditableNode(nodeId, username);
    NodeState storedState = nodeData.getState() == null ? NodeState.INITIAL : nodeData.getState();
    Map<Locale, State> storedLabels = descriptionService.getDescriptions(nodeData.getId());
    PageKey pageKey = resolvePageKey(storedState, update, username);
    checkDescriptions(update.getDescriptions());
    NodeSchedule schedule = update.getSchedule();
    if (schedule != null && !schedule.isCleared()) {
      requireSchedule(schedule.start(), schedule.end(), !Boolean.FALSE.equals(update.getVisible()));
    }
    PageKey createdPageKey = null;
    PageState previousPageState = null;
    boolean linkWritten = false;
    boolean permissionsWritten = false;
    boolean nodeStepStarted = false;
    try {
      if (update.getNewPage() != null) {
        createdPageKey = createItemPage(nodeData.getSiteKey(), update, username);
        pageKey = createdPageKey;
      } else if (pageKey != null
                 && (update.getLink() != null || update.getAccessPermissions() != null || update.getEditPermission() != null)) {
        previousPageState = readPageState(pageKey);
        if (update.getLink() != null) {
          pageLayoutService.updatePageLink(pageKey, update.getLink(), username);
          linkWritten = true;
        }
        if (update.getAccessPermissions() != null || update.getEditPermission() != null) {
          List<String> accessPermissions = update.getAccessPermissions() == null ? previousPageState.getAccessPermissions() :
                                                                                  update.getAccessPermissions();
          String editPermission = update.getEditPermission() == null ? previousPageState.getEditPermission() :
                                                                      update.getEditPermission();
          pageLayoutService.updatePagePermissions(pageKey, new PermissionUpdateModel(accessPermissions, editPermission), username);
          permissionsWritten = true;
        }
      }
      nodeStepStarted = true;
      writeNodeState(nodeData, mergeNodeState(storedState, update, pageKey), mergeTranslations(storedLabels, update), username);
    } catch (Exception e) {
      if (nodeStepStarted) {
        restoreNodeLabels(nodeData.getId(), storedLabels);
      }
      if (permissionsWritten) {
        restorePagePermissions(pageKey, previousPageState, username);
      }
      if (linkWritten) {
        restorePageLink(pageKey, previousPageState, username);
      }
      if (createdPageKey != null) {
        removePageLeftBehind(createdPageKey);
      }
      throw e;
    }
    return navigationService.getNodeById(nodeId);
  }

  /**
   * Writes a node's labels and state, then what the page change makes
   * searchable: the newly referenced page, and the previously referenced one
   * when this node was its last.
   */
  void writeNodeState(NodeData nodeData, NodeState nodeState, Map<Locale, State> translations, String username) {
    long nodeId = Long.parseLong(nodeData.getId());
    PageKey previousPageKey = nodeData.getState() == null ? null : nodeData.getState().getPageRef();
    if (translations != null) {
      saveNodeTranslations(nodeData.getId(), translations);
    }
    navigationService.updateNode(nodeId, nodeState);

    // A node's name — the only part of its URI it owns — can't be changed
    // here (NavigationUpdateModel carries no name, and nothing else renames a
    // node), so neither this node's URI nor any of its descendants' can move.
    // The one thing that does change what is searchable is the page this node
    // points to: the newly referenced page becomes reachable at this URI, and
    // the previously referenced one may have just lost its last node — in
    // which case its indexed content block would keep a pagePath that now
    // leads to a different page entirely.
    PageKey newPageKey = nodeState.getPageRef();
    if (!Objects.equals(previousPageKey, newPageKey)) {
      if (newPageKey != null) {
        broadcastPageUpdated(newPageKey, username);
      }
      if (previousPageKey != null) {
        unindexPagesNoLongerReachable(nodeData.getSiteKey(), Set.of(previousPageKey));
      }
    }
  }

  public void deleteNode(long nodeId,
                         long delay,
                         String username) throws ObjectNotFoundException,
                                          IllegalAccessException {
    NodeData nodeData = navigationService.getNodeById(nodeId);
    if (nodeData == null) {
      throw new ObjectNotFoundException(String.format(NODE_NOT_FOUND_MESSAGE, nodeId));
    } else if (!aclService.canEditNavigation(nodeData.getSiteKey(), username) || isSystemVisibility(nodeData)) {
      throw new IllegalAccessException();
    }
    if (delay > 0) {
      QUEUE.put(nodeId, username);
      scheduledExecutor.schedule(() -> deletePendingNode(nodeId), delay, TimeUnit.SECONDS);
    } else {
      deleteNode(nodeId);
    }
  }

  public void undoDeleteNode(long nodeId, String username) throws ObjectNotFoundException {
    // Removed here, the delayed deletion finds nothing to delete; removed there
    // first, the node is deleted already
    if (username == null || !QUEUE.remove(nodeId, username)) {
      throw new ObjectNotFoundException(String.format("Node with id %s doesn't exist in queue", nodeId));
    }
  }

  @PostConstruct
  public void init() {
    ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1);
    // The deletions still waiting for their delay at stop are run by destroy
    executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
    scheduledExecutor = executor;
  }

  /**
   * Lets a deletion that is running end, up to {@link #STOP_TIMEOUT} seconds,
   * then runs the deletions still waiting for their delay.
   */
  @PreDestroy
  public void destroy() {
    if (scheduledExecutor != null) {
      // A deletion running now ends: interrupted, it would be lost
      scheduledExecutor.shutdown();
      try {
        if (!scheduledExecutor.awaitTermination(STOP_TIMEOUT, TimeUnit.SECONDS)) {
          LOG.warn("A navigation node deletion did not end within {} seconds of the stop", STOP_TIMEOUT);
        }
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    deletePendingNodes();
  }

  /**
   * Runs the deletions still waiting for their delay, which would be lost with
   * this node: their undo is no longer possible.
   */
  public void deletePendingNodes() {
    new ArrayList<>(QUEUE.keySet()).forEach(this::deletePendingNode);
  }

  private void deletePendingNode(long nodeId) {
    if (QUEUE.remove(nodeId) == null) {
      // Undone, or deleted already
      return;
    }
    try {
      deleteNode(nodeId);
    } catch (RuntimeException e) {
      LOG.warn("Error deleting the navigation node {}", nodeId, e);
    }
  }

  /**
   * Moves a navigation node under a destination node, with its subtree. The
   * user needs the right to edit the navigation of the site the node is in and
   * of the site of the destination. A node of SYSTEM visibility moves inside
   * its own site only, and so does a node holding one. The destination is
   * neither the node nor one of its descendants, and the node is not the root
   * of a site.
   *
   * @param  nodeId                   the node to move
   * @param  destinationParentId      the new parent, the current one when null
   * @param  previousNodeId           the sibling the node is placed after: first
   *                                    when null, last when it is not a child of
   *                                    the destination
   * @param  username                 the user moving it
   * @throws ObjectNotFoundException  node or destination absent
   * @throws IllegalAccessException   the user cannot edit the navigation of the
   *                                    node's site or of the destination's
   *                                    site, a SYSTEM node, moved or under the
   *                                    moved one, would leave its site, or a
   *                                    page of a subtree moved to another site
   *                                    cannot be viewed
   * @throws IllegalArgumentException the node is the root of a site, or the
   *                                    destination is the node or one of its
   *                                    descendants
   */
  public void moveNode(long nodeId,
                       Long destinationParentId,
                       Long previousNodeId,
                       String username) throws ObjectNotFoundException,
                                        IllegalAccessException,
                                        IllegalArgumentException {
    NodeData nodeData = navigationService.getNodeById(nodeId);
    if (nodeData == null) {
      throw new ObjectNotFoundException(String.format(NODE_NOT_FOUND_MESSAGE, nodeId));
    } else if (!aclService.canEditNavigation(nodeData.getSiteKey(), username)) {
      throw new IllegalAccessException();
    } else if (isSiteRoot(nodeData)) {
      throw new IllegalArgumentException(NODE_MOVE_NOT_ACCEPTED);
    }
    if (destinationParentId == null) {
      destinationParentId = Long.parseLong(nodeData.getParentId());
    }
    NodeData destinationNodeData = navigationService.getNodeById(destinationParentId);
    if (destinationNodeData == null) {
      throw new ObjectNotFoundException(String.format(NODE_NOT_FOUND_MESSAGE, destinationParentId));
    } else if (!aclService.canEditNavigation(destinationNodeData.getSiteKey(), username)) {
      throw new IllegalAccessException();
    }
    boolean changesSite = !Objects.equals(destinationNodeData.getSiteKey(), nodeData.getSiteKey());
    if (changesSite && isSystemVisibility(nodeData)) {
      throw new IllegalAccessException();
    } else if (isNodeOrDescendant(destinationNodeData, nodeId)) {
      throw new IllegalArgumentException(NODE_MOVE_NOT_ACCEPTED);
    }
    if (changesSite) {
      NodeContext<NodeContext<Object>> movedNode = findNodeById(navigationService.loadNode(nodeData.getSiteKey()),
                                                                String.valueOf(nodeId));
      if (hasSystemDescendant(movedNode)) {
        throw new IllegalAccessException();
      }
      requireSubtreePagesViewable(nodeData, movedNode, username);
    }
    navigationService.moveNode(nodeId, Long.parseLong(nodeData.getParentId()), destinationParentId, previousNodeId);

    // The moved subtree has to be looked up in the site it landed in, not the
    // one it came from: the destination parent is allowed to belong to another
    // site, and the node wouldn't be found in the source site's tree anymore —
    // leaving every page it carries indexed with the URI it had before the move.
    broadcastPagesUpdated(destinationNodeData.getSiteKey(), nodeId, username);
  }

  /**
   * Whether the destination is the node itself or sits under it, read by walking
   * up from the destination to the root of its site
   *
   * @param  destinationNodeData the destination, as stored
   * @param  nodeId              the id of the node moved
   * @return                     true when the walk meets the node
   */
  private boolean isNodeOrDescendant(NodeData destinationNodeData, long nodeId) {
    String movedNodeId = String.valueOf(nodeId);
    NodeData current = destinationNodeData;
    while (current != null) {
      if (movedNodeId.equals(current.getId())) {
        return true;
      }
      current = isSiteRoot(current) ? null : navigationService.getNodeById(Long.parseLong(current.getParentId()));
    }
    return false;
  }

  /**
   * As the navigation storage reads it, the root of a site has no parent or is
   * its own parent
   *
   * @param  nodeData the node, as stored
   * @return          true when it is the root of a site
   */
  private boolean isSiteRoot(NodeData nodeData) {
    return nodeData.getParentId() == null || nodeData.getParentId().equals(nodeData.getId());
  }

  /**
   * A node moved to another site is listed there with the pages it carries:
   * one the user may not view, at the node or under it, refuses the move as
   * a node the user is not allowed to move, as {@link #getNode} refuses a node
   * the user may not read: the node is one the user can see, and the refusal
   * names no page. A move inside one site keeps every page as it is and is
   * not checked. A draft node (stored with the visibility DRAFT, as
   * createDraftNode writes it) under the moved node is skipped with its
   * branch, as the navigation listings skip it: another editor's leftover
   * draft page does not refuse the move.
   *
   * @param  nodeData                the node moved, as stored
   * @param  movedNode               the node moved, with its subtree
   * @param  username                the user moving it
   * @throws IllegalAccessException a page the node or its descendants point
   *                                  at exists and the user may not view it
   */
  private void requireSubtreePagesViewable(NodeData nodeData,
                                           NodeContext<NodeContext<Object>> movedNode,
                                           String username) throws IllegalAccessException {
    Set<PageKey> pageKeys = new HashSet<>();
    if (nodeData.getState() != null && nodeData.getState().getPageRef() != null) {
      pageKeys.add(nodeData.getState().getPageRef());
    }
    collectPagesOutsideDrafts(movedNode, pageKeys);
    for (PageKey pageKey : pageKeys) {
      if (layoutService.getPageContext(pageKey) != null && !aclService.canViewPage(pageKey, username)) {
        throw new IllegalAccessException();
      }
    }
  }

  public NodeData getNode(long nodeId,
                          String username) throws ObjectNotFoundException,
                                           IllegalAccessException {
    NodeData nodeData = navigationService.getNodeById(nodeId);
    if (nodeData == null) {
      throw new ObjectNotFoundException(String.format(NODE_NOT_FOUND_MESSAGE, nodeId));
    } else if (!aclService.canViewNavigation(nodeData.getSiteKey(), nodeData.getState().getPageRef(), username)) {
      throw new IllegalAccessException();
    }
    return nodeData;
  }

  public NodeLabel getNodeLabels(long nodeId, String username) throws ObjectNotFoundException, IllegalAccessException {
    NodeData nodeData = navigationService.getNodeById(nodeId);
    if (nodeData == null) {
      throw new ObjectNotFoundException(String.format(NODE_NOT_FOUND_MESSAGE, nodeId));
    } else {
      SiteKey siteKey = nodeData.getSiteKey();
      if (!aclService.canViewNavigation(siteKey, nodeData.getState().getPageRef(), username)) {
        throw new IllegalAccessException();
      }
    }
    return getNodeLabels(nodeData, nodeId);
  }

  private NodeLabel getNodeLabels(NodeData nodeData, long nodeId) {
    Map<Locale, State> nodeLabels = descriptionService.getDescriptions(String.valueOf(nodeId));
    // a language may store a description and no name: names are synthesized
    // when none is stored, the descriptions kept beside them
    if (nodeLabels == null || nodeLabels.values().stream().allMatch(state -> state.getName() == null)) {
      Map<Locale, State> nodeLocalizedLabels = new HashMap<>();
      localeConfigService.getLocalConfigs().forEach(localeConfig -> {
        Locale locale = localeConfig.getLocale();
        String label = nodeData.getState().getLabel();
        if (ExpressionUtil.isResourceBindingExpression(label)) {
          SiteKey siteKey = nodeData.getSiteKey();
          ResourceBundle nodeLabelResourceBundle = resourceBundleManager.getNavigationResourceBundle(getLocaleName(locale),
                                                                                                     siteKey.getTypeName(),
                                                                                                     siteKey.getName());
          if (nodeLabelResourceBundle != null) {
            label = ExpressionUtil.getExpressionValue(nodeLabelResourceBundle, label);
          }
        }
        State stored = nodeLabels == null ? null : nodeLabels.get(locale);
        nodeLocalizedLabels.put(locale, new State(label, stored == null ? null : stored.getDescription()));
      });
      if (nodeLabels != null) {
        nodeLabels.forEach((locale, state) -> nodeLocalizedLabels.putIfAbsent(locale, new State(null, state.getDescription())));
      }
      return toNodeLabel(nodeLocalizedLabels);
    } else {
      return toNodeLabel(nodeLabels);
    }
  }

  public String getNodeUri(long nodeId, String username) throws IllegalAccessException, ObjectNotFoundException {
    NodeData node = getNode(nodeId, username);
    return getNodeUri(node);
  }

  public String getNodeUri(NodeData node) {
    SiteKey siteKey = node.getSiteKey();

    StringBuilder uriBuilder = new StringBuilder();
    buildUri(node, uriBuilder);
    Router router = webController.getRouter();

    Map<QualifiedName, String> params = new HashMap<>();
    if (siteKey.getType() == SiteType.GROUP_TEMPLATE || siteKey.getType() == SiteType.PORTAL_TEMPLATE) {
      PortalConfig portalConfig = layoutService.getPortalConfig(siteKey);
      params.put(WebAppController.HANDLER_PARAM, PortalTemplateRequestHandler.HANDLER_NAME);
      params.put(PortalTemplateRequestHandler.REQUEST_SITE_ID, (portalConfig.getStorageId().split("_"))[1]);
      params.put(PortalTemplateRequestHandler.REQUEST_PATH, uriBuilder.toString().replaceFirst("/", ""));
      params.put(PortalTemplateRequestHandler.LANG, Locale.ENGLISH.toLanguageTag());
    } else {
      params.put(WebAppController.HANDLER_PARAM, PortalRequestHandler.HANDLER_NAME);
      params.put(PortalRequestHandler.REQUEST_SITE_NAME, siteKey.getName());
      params.put(PortalRequestHandler.REQUEST_SITE_TYPE, siteKey.getTypeName());
      params.put(PortalRequestHandler.REQUEST_PATH, uriBuilder.toString().replaceFirst("/", ""));
      params.put(PortalRequestHandler.LANG, Locale.ENGLISH.toLanguageTag());
    }
    return router.render(params).replace("/en", "").replace("?lang=en", "").replace("&lang=en", "");
  }

  /**
   * @param  siteKey the site whose navigation is walked
   * @return         the pages that a node of the site's navigation leads to,
   *                 pages of other sites included, whereas the search index
   *                 resolves a page's path in its own site's navigation
   */
  public Set<PageKey> getReachablePages(SiteKey siteKey) {
    Set<PageKey> pageKeys = new HashSet<>();
    collectPages(navigationService.loadNode(siteKey), pageKeys);
    return pageKeys;
  }

  @ContainerTransactional
  public void deleteNode(long nodeId) {
    NodeData nodeData = navigationService.getNodeById(nodeId);
    NodeState state = nodeData == null ? null : nodeData.getState();
    PageKey pageKey = state == null ? null : state.getPageRef();
    SiteKey siteKey = nodeData == null ? null : nodeData.getSiteKey();

    Set<PageKey> pageKeys = new HashSet<>();
    if (pageKey != null) {
      pageKeys.add(pageKey);
    }
    // Deleting a node cascades to its entire subtree (NodeEntity#children is
    // mapped with CascadeType.ALL), so the pages carried by its descendants can
    // become unreachable as well. They have to be collected before the
    // deletion, while the subtree still exists.
    if (siteKey != null) {
      collectSubtreePages(siteKey, String.valueOf(nodeId), pageKeys);
    }

    navigationService.deleteNode(nodeId);

    if (siteKey != null) {
      unindexPagesNoLongerReachable(siteKey, pageKeys);
    }
  }

  /**
   * Adds to {@code pageKeys} every page referenced by the node identified by
   * {@code nodeId} or by any of its descendants.
   *
   * @param siteKey  the site the node belongs to
   * @param nodeId   the node whose subtree to walk
   * @param pageKeys the collected page keys, mutated in place
   */
  private void collectSubtreePages(SiteKey siteKey, String nodeId, Set<PageKey> pageKeys) {
    try {
      NodeContext<NodeContext<Object>> node = findNodeById(navigationService.loadNode(siteKey), nodeId);
      collectPages(node, pageKeys);
    } catch (Exception e) {
      LOG.debug("Cannot collect the pages carried by the subtree of node {}", nodeId, e);
    }
  }

  private NodeContext<NodeContext<Object>> findNodeById(NodeContext<NodeContext<Object>> node, String nodeId) {
    if (node == null) {
      return null;
    }
    if (nodeId.equals(node.getId())) {
      return node;
    }
    int count = node.getNodeCount();
    for (int i = 0; i < count; i++) {
      NodeContext<NodeContext<Object>> found = findNodeById(node.get(i), nodeId);
      if (found != null) {
        return found;
      }
    }
    return null;
  }

  /**
   * Same walk as {@link #collectPages}, leaving out a draft node and its
   * branch: a draft is listed to no one, its page included. A draft is a node
   * stored with the visibility {@link Visibility#DRAFT} that carries the draft
   * marker in its name, as {@link #createDraftNode} and the section templates
   * write it: a regular node whose name happens to carry the marker is
   * walked, as the name alone is no proof of a draft (a caller of
   * {@link #createNode} chooses it). The marker is read as
   * LayoutDraftService.isDraftNode reads it, that service depending on this
   * one.
   */
  private void collectPagesOutsideDrafts(NodeContext<NodeContext<Object>> node, Set<PageKey> pageKeys) {
    if (node == null) {
      return;
    }
    NodeState state = node.getState();
    if (state != null
        && state.getVisibility() == Visibility.DRAFT
        && StringUtils.contains(node.getName(), LayoutDraftService.DRAFT_NAME_MARKER)) {
      return;
    }
    if (state != null && state.getPageRef() != null) {
      pageKeys.add(state.getPageRef());
    }
    int count = node.getNodeCount();
    for (int i = 0; i < count; i++) {
      collectPagesOutsideDrafts(node.get(i), pageKeys);
    }
  }

  private void collectPages(NodeContext<NodeContext<Object>> node, Set<PageKey> pageKeys) {
    if (node == null) {
      return;
    }
    NodeState state = node.getState();
    if (state != null && state.getPageRef() != null) {
      pageKeys.add(state.getPageRef());
    }
    int count = node.getNodeCount();
    for (int i = 0; i < count; i++) {
      collectPages(node.get(i), pageKeys);
    }
  }

  /**
   * A page carrying an indexed content block stays searchable only as long
   * as some navigation node still leads to it — deleting the last node
   * pointing to a page doesn't delete the page itself (nothing else does
   * either), so without this check its content block would stay indexed
   * forever with a search result that leads nowhere.
   * <p>
   * The site's navigation tree is loaded (with {@code Scope.ALL}) and walked
   * exactly once for the whole set: deleting a section carrying dozens of
   * descendant pages must not turn into one full tree load per page.
   *
   * @param siteKey the site the deleted node belonged to
   * @param pageKeys the pages the just-deleted subtree used to point to
   */
  private void unindexPagesNoLongerReachable(SiteKey siteKey, Set<PageKey> pageKeys) {
    if (pageKeys.isEmpty()) {
      return;
    }
    try {
      Set<PageKey> reachablePages = getReachablePages(siteKey);
      pageKeys.stream().filter(pageKey -> !reachablePages.contains(pageKey)).forEach(this::broadcastPageUnreachable);
    } catch (Exception e) {
      LOG.debug("Cannot check whether pages {} are still reachable from navigation of site {}", pageKeys, siteKey, e);
    }
  }

  private void broadcastPageUnreachable(PageKey pageKey) {
    try {
      Page page = layoutService.getPage(pageKey);
      if (page != null) {
        listenerService.broadcast(PAGE_UNREACHABLE_EVENT, this, page);
      }
    } catch (Exception e) {
      LOG.debug("Cannot broadcast that page {} is no longer reachable from navigation", pageKey, e);
    }
  }

  /**
   * Renaming or moving a node changes the portal URI of the page it points
   * to, and of every page carried by its descendants. That URI is stored at
   * index time ({@code pagePath}), so the pages have to be re-indexed or
   * their search results would keep pointing at a URL that now 404s.
   *
   * @param siteKey the site the node belongs to
   * @param nodeId the node whose subtree's URIs just changed
   * @param username the user who made the change
   */
  private void broadcastPagesUpdated(SiteKey siteKey, long nodeId, String username) {
    if (siteKey == null) {
      return;
    }
    Set<PageKey> pageKeys = new HashSet<>();
    collectSubtreePages(siteKey, String.valueOf(nodeId), pageKeys);
    pageKeys.forEach(pageKey -> broadcastPageUpdated(pageKey, username));
  }

  private void broadcastPageUpdated(PageKey pageKey, String username) {
    try {
      listenerService.broadcast(PageLayoutService.PAGE_UPDATED_EVENT, username, pageKey.format());
    } catch (Exception e) {
      LOG.debug("Cannot broadcast the update of page {} after its navigation node changed", pageKey, e);
    }
  }

  public NodeContext<NodeContext<Object>> findNode(NodeContext<NodeContext<Object>> node, String name) {
    if (node == null || StringUtils.equals(node.getName(), name)) {
      return node;
    } else if (node.getNodeCount() > 0) {
      int count = node.getNodeCount();
      while (--count >= 0) {
        NodeContext<NodeContext<Object>> next = node.get(count);
        NodeContext<NodeContext<Object>> result = findNode(next, name);
        if (result != null) {
          return result;
        }
      }
    }
    return null;
  }

  private NodeState buildNodeState(String label, // NOSONAR
                                   String icon,
                                   String iconColor,
                                   PageKey pageKey,
                                   String target,
                                   boolean visible,
                                   boolean draft,
                                   boolean scheduled,
                                   Long startScheduleDate,
                                   Long endScheduleDate,
                                   boolean pasteMode) {
    if (visible
        && scheduled
        && startScheduleDate != null
        && endScheduleDate != null) {
      checkSchedule(startScheduleDate, endScheduleDate, pasteMode);
      return new NodeState(label,
                           icon,
                           iconColor,
                           startScheduleDate,
                             endScheduleDate,
                             Visibility.TEMPORAL,
                             pageKey,
                             null,
                             target,
                             System.currentTimeMillis());
    } else {
      Visibility visibility;
      if (draft) {
        visibility = Visibility.DRAFT;
      } else if (visible) {
        visibility = Visibility.DISPLAYED;
      } else {
        visibility = Visibility.HIDDEN;
      }
      return new NodeState(label,
                           icon,
                           iconColor,
                           -1,
                           -1,
                           visibility,
                           pageKey,
                           null,
                           target,
                           System.currentTimeMillis());
    }
  }

  /**
   * A schedule given to a caller outside the drawer: both bounds, a visible
   * node, and the drawer's own rules on the bounds
   */
  private void requireSchedule(Long startScheduleDate, Long endScheduleDate, boolean visible) {
    if (startScheduleDate == null || endScheduleDate == null) {
      throw new IllegalArgumentException(SCHEDULE_INCOMPLETE);
    } else if (!visible) {
      throw new IllegalArgumentException(SCHEDULE_ON_HIDDEN_NODE);
    }
    checkSchedule(startScheduleDate, endScheduleDate, false);
  }

  private void checkSchedule(long startScheduleDate, long endScheduleDate, boolean pasteMode) {
    if (startScheduleDate > endScheduleDate) {
      throw new IllegalArgumentException(SCHEDULE_END_BEFORE_START);
    } else if (System.currentTimeMillis() > startScheduleDate && !pasteMode) {
      throw new IllegalArgumentException(SCHEDULE_START_PAST);
    }
  }

  /**
   * The drawer's name rule, applied to a caller outside it: the character
   * class, no draft marker, unique among the parent's stored children
   */
  private void requireNodeName(NodeContext<NodeContext<Object>> parent, String name) {
    if (name == null
        || !NODE_NAME_PATTERN.matcher(name).matches()
        || name.contains(LayoutDraftService.DRAFT_NAME_MARKER)
        || childNamed(parent, name) != null) {
      throw new IllegalArgumentException(NODE_NAME_NOT_ACCEPTED);
    }
  }

  private NodeContext<NodeContext<Object>> childNamed(NodeContext<NodeContext<Object>> parent, String name) {
    if (parent == null) {
      return null;
    }
    int count = parent.getNodeCount();
    for (int i = 0; i < count; i++) {
      NodeContext<NodeContext<Object>> child = parent.get(i);
      if (StringUtils.equals(child.getName(), name)) {
        return child;
      }
    }
    return null;
  }

  /**
   * A node written by a creation that then failed on its labels is removed
   * by the id its write returned, with what it reaches
   */
  private void removeNodeLeftBehind(long nodeId) {
    try {
      deleteNode(nodeId);
    } catch (Exception e) {
      LOG.warn("Navigation node {} left by a failed creation could not be removed", nodeId, e);
    }
  }

  private void removePageLeftBehind(PageKey pageKey) {
    try {
      layoutService.remove(pageKey);
    } catch (Exception e) {
      LOG.warn("Page {} left by a failed navigation write could not be removed", pageKey, e);
    }
  }

  private void restoreNodeLabels(String nodeId, Map<Locale, State> storedLabels) {
    try {
      descriptionService.setDescriptions(nodeId, storedLabels);
    } catch (Exception e) {
      LOG.warn("Translations of node {} could not be put back after a failed navigation write", nodeId, e);
    }
  }

  private void restorePagePermissions(PageKey pageKey, PageState previousPageState, String username) {
    try {
      pageLayoutService.updatePagePermissions(pageKey,
                                              new PermissionUpdateModel(previousPageState.getAccessPermissions(),
                                                                        previousPageState.getEditPermission()),
                                              username);
    } catch (Exception e) {
      LOG.warn("Permissions of page {} could not be put back after a failed navigation write", pageKey, e);
    }
  }

  private void restorePageLink(PageKey pageKey, PageState previousPageState, String username) {
    try {
      pageLayoutService.updatePageLink(pageKey, previousPageState.getLink(), username);
    } catch (Exception e) {
      LOG.warn("Link of page {} could not be put back after a failed navigation write", pageKey, e);
    }
  }

  private PageKey createItemPage(SiteKey siteKey, NavigationItemUpdate update, String username) throws ObjectNotFoundException,
                                                                                                 IllegalAccessException {
    PageCreateModel pageModel = update.getNewPage();
    pageModel.setPageSiteType(siteKey.getTypeName());
    pageModel.setPageSiteName(siteKey.getName());
    if (pageModel.getAccessPermissions() == null && update.getAccessPermissions() != null) {
      pageModel.setAccessPermissions(update.getAccessPermissions().toArray(new String[0]));
    }
    if (pageModel.getEditPermission() == null) {
      pageModel.setEditPermission(update.getEditPermission());
    }
    return pageLayoutService.createPage(pageModel, username).getKey();
  }

  private PageKey resolvePageKey(NodeState storedState,
                                 NavigationItemUpdate update,
                                 String username) throws ObjectNotFoundException {
    if (update.isDetachPage()) {
      return null;
    } else if (update.getPageRef() != null) {
      return getViewablePageKey(update.getPageRef(), storedState.getPageRef(), username);
    } else {
      return storedState.getPageRef();
    }
  }

  private PageState readPageState(PageKey pageKey) throws ObjectNotFoundException {
    PageContext pageContext = layoutService.getPageContext(pageKey);
    if (pageContext == null || pageContext.getState() == null) {
      throw new ObjectNotFoundException(String.format("Page with key %s doesn't exist", pageKey));
    }
    return pageContext.getState();
  }

  /**
   * The stored state with what was given over it: a schedule makes the node
   * temporal on its bounds, a cleared one displayed when the node was
   * temporal and leaves any other visibility as it is, visible false hidden,
   * visible true displayed unless a schedule stands
   */
  private NodeState mergeNodeState(NodeState storedState, NavigationItemUpdate update, PageKey pageKey) {
    NodeState.Builder builder = storedState.builder().pageRef(pageKey).updatedDate(System.currentTimeMillis());
    if (update.getLabel() != null) {
      builder.label(update.getLabel());
    }
    if (update.getIcon() != null) {
      builder.icon(update.getIcon());
    }
    if (update.getIconColor() != null) {
      builder.iconColor(toIconColor(update.getIconColor()));
    }
    if (update.getTarget() != null) {
      builder.target(update.getTarget());
    }
    NodeSchedule schedule = update.getSchedule();
    if (schedule != null && !schedule.isCleared()) {
      builder.visibility(Visibility.TEMPORAL).startPublicationTime(schedule.start()).endPublicationTime(schedule.end());
    } else if (Boolean.FALSE.equals(update.getVisible())) {
      builder.visibility(Visibility.HIDDEN).startPublicationTime(-1).endPublicationTime(-1);
    } else if ((schedule != null && storedState.getVisibility() == Visibility.TEMPORAL)
               || (Boolean.TRUE.equals(update.getVisible()) && storedState.getVisibility() != Visibility.TEMPORAL)) {
      builder.visibility(Visibility.DISPLAYED).startPublicationTime(-1).endPublicationTime(-1);
    }
    return builder.build();
  }

  /**
   * The stored translations with the given ones over them, then the label as
   * the default language's, as the drawer writes it
   */
  private Map<Locale, State> mergeTranslations(Map<Locale, State> storedLabels, NavigationItemUpdate update) {
    Map<String, String> labels = update.getLabels() == null ? new HashMap<>() : new HashMap<>(update.getLabels());
    if (update.getLabel() != null) {
      labels.put(localeConfigService.getDefaultLocaleConfig().getLocale().toLanguageTag(), update.getLabel());
    }
    return mergeTranslations(storedLabels, labels, update.getDescriptions());
  }

  /**
   * The stored name and description of each language with the given ones
   * over them: a null text leaves the stored one, a blank one removes it, and
   * a language left with neither is dropped
   */
  private Map<Locale, State> mergeTranslations(Map<Locale, State> stored,
                                               Map<String, String> labels,
                                               Map<String, String> descriptions) {
    Map<Locale, String[]> merged = new HashMap<>();
    if (stored != null) {
      stored.forEach((locale, state) -> merged.put(locale, new String[] { state.getName(), state.getDescription() }));
    }
    mergeTexts(merged, labels, 0);
    mergeTexts(merged, descriptions, 1);
    Map<Locale, State> translations = new HashMap<>();
    merged.forEach((locale, texts) -> {
      if (texts[0] != null || texts[1] != null) {
        translations.put(locale, new State(texts[0], texts[1]));
      }
    });
    return translations;
  }

  private void mergeTexts(Map<Locale, String[]> merged, Map<String, String> texts, int index) {
    if (texts != null) {
      texts.forEach((tag, text) -> {
        if (text != null) {
          merged.computeIfAbsent(Locale.forLanguageTag(tag), locale -> new String[2])[index] = StringUtils.isBlank(text) ? null :
                                                                                                                         text.trim();
        }
      });
    }
  }

  private void saveNodeTranslations(String nodeId, Map<Locale, State> translations) {
    descriptionService.setDescriptions(nodeId, translations == null ? Collections.emptyMap() : translations);
  }

  private void checkDescriptions(Map<String, String> descriptions) {
    if (descriptions != null
        && descriptions.values().stream().anyMatch(text -> text != null && text.trim().length() > MAX_DESCRIPTION_LENGTH)) {
      throw new IllegalArgumentException(DESCRIPTION_TOO_LONG);
    }
  }

  /**
   * @return the color as stored, null for a blank one
   * @throws IllegalArgumentException a color that is not a CSS hex color of
   *                                    3, 4, 6 or 8 digits
   */
  private String toIconColor(String iconColor) {
    if (StringUtils.isBlank(iconColor)) {
      return null;
    } else if (!ICON_COLOR_PATTERN.matcher(iconColor.trim()).matches()) {
      throw new IllegalArgumentException(ICON_COLOR_NOT_ACCEPTED);
    }
    return iconColor.trim();
  }

  /**
   * The page a caller points a node at. A page the node does not point at
   * yet needs the right to view it, and one the user may not view is refused
   * exactly as a page that does not exist, so that the answer does not tell
   * whether a page key exists. The page the node already points at is not
   * chosen by the caller and is returned as it is.
   *
   * @param  pageRef                 the page reference the caller gave, blank
   *                                   for none
   * @param  storedPageKey           the page the node points at already, null
   *                                   for a node being created
   * @param  username                the user pointing the node
   * @return                         the page key, null for no page
   * @throws ObjectNotFoundException the page does not exist or the user may
   *                                   not view it
   */
  private PageKey getViewablePageKey(String pageRef,
                                     PageKey storedPageKey,
                                     String username) throws ObjectNotFoundException {
    PageKey pageKey = getPageKey(pageRef);
    if (pageKey != null
        && !pageKey.equals(storedPageKey)
        && !aclService.canViewPage(pageKey, username)) {
      throw new ObjectNotFoundException(String.format(PAGE_NOT_FOUND_MESSAGE, pageRef));
    }
    return pageKey;
  }

  private PageKey getPageKey(String pageRef) throws ObjectNotFoundException, IllegalArgumentException {
    if (StringUtils.isNotBlank(pageRef)) {
      PageContext pageContext = layoutService.getPageContext(PageKey.parse(pageRef));
      if (pageContext == null) {
        throw new ObjectNotFoundException(String.format(PAGE_NOT_FOUND_MESSAGE, pageRef));
      } else {
        return pageContext.getKey();
      }
    } else {
      return null;
    }
  }

  private void buildUri(NodeData node, StringBuilder uriBuilder) {
    if (StringUtils.isNotBlank(node.getName())
        && !StringUtils.equals(node.getName(), "default")) {
      uriBuilder.insert(0, node.getName());
      if (!uriBuilder.isEmpty()) {
        uriBuilder.insert(0, "/");
      }
    }
    if (StringUtils.isNotBlank(node.getParentId())) {
      NodeData parentNode = navigationService.getNodeById(Long.parseLong(node.getParentId()));
      buildUri(parentNode, uriBuilder);
    }
  }

  public NodeLabel toNodeLabel(Map<Locale, State> nodeLabels) {
    Locale defaultLocale = localeConfigService.getDefaultLocaleConfig() == null ? Locale.ENGLISH :
                                                                                localeConfigService.getDefaultLocaleConfig()
                                                                                                   .getLocale();
    String defaultLanguage = defaultLocale.getLanguage();
    Map<String, String> supportedLanguages =
                                           CollectionUtils.isEmpty(localeConfigService.getLocalConfigs()) ?
                                                                                                          Collections.singletonMap(defaultLocale.toLanguageTag(),
                                                                                                                                   defaultLocale.getDisplayName()) :
                                                                                                          localeConfigService.getLocalConfigs()
                                                                                                                             .stream()
                                                                                                                             .filter(localeConfig -> !StringUtils.equals(localeConfig.getLocale()
                                                                                                                                                                                     .toLanguageTag(),
                                                                                                                                                                         "ma"))
                                                                                                                             .map(LocaleConfig::getLocale)
                                                                                                                             .collect(Collectors.toMap(Locale::toLanguageTag,
                                                                                                                                                       Locale::getDisplayName));
    // in tag order: a default language that stores no name takes its base language's (ar for ar-OM), else the
    // English one, else the first by tag
    Map<String, String> localized = new TreeMap<>();
    NodeLabel nodeLabel = new NodeLabel();
    if (MapUtils.isNotEmpty(nodeLabels)) {
      for (Map.Entry<Locale, State> entry : nodeLabels.entrySet()) {
        Locale locale = entry.getKey();
        State state = entry.getValue();
        if (state.getName() != null) {
          localized.put(locale.toLanguageTag(), state.getName());
        }
      }
      if (!localized.containsKey(defaultLocale.toLanguageTag()) && !localized.isEmpty()) {
        String baseName = localized.get(defaultLocale.getLanguage());
        localized.put(defaultLocale.toLanguageTag(),
                      baseName != null ? baseName :
                                       localized.getOrDefault(Locale.ENGLISH.toLanguageTag(),
                                                              localized.values().iterator().next()));
      }
      nodeLabel.setLabels(localized.isEmpty() ? null : localized);
    }
    Map<String, String> descriptions = new HashMap<>();
    if (MapUtils.isNotEmpty(nodeLabels)) {
      nodeLabels.forEach((locale, state) -> {
        if (state.getDescription() != null) {
          descriptions.put(locale.toLanguageTag(), state.getDescription());
        }
      });
    }
    nodeLabel.setDescriptions(descriptions);
    nodeLabel.setDefaultLanguage(defaultLanguage);
    nodeLabel.setSupportedLanguages(supportedLanguages);
    return nodeLabel;
  }

  private String getLocaleName(Locale locale) {
    return locale.toLanguageTag().replace("-", "_"); // Use same name as
                                                     // localeConfigService
  }
  
  private boolean isDisplayedAt(NodeState state, long now) {
    if (state == null) {
      return false;
    } else if (state.getVisibility() == null || state.getVisibility() == Visibility.DISPLAYED) {
      return true;
    } else if (state.getVisibility() == Visibility.TEMPORAL) {
      return (state.getStartPublicationTime() == -1 || now >= state.getStartPublicationTime())
          && (state.getEndPublicationTime() == -1 || now <= state.getEndPublicationTime());
    } else {
      return false;
    }
  }

  private boolean isSystemVisibility(NodeData nodeData) {
    return nodeData.getState() != null && Visibility.SYSTEM.equals(nodeData.getState().getVisibility());
  }

  private boolean hasSystemDescendant(NodeContext<NodeContext<Object>> node) {
    int count = node == null ? 0 : node.getNodeCount();
    for (int i = 0; i < count; i++) {
      NodeContext<NodeContext<Object>> child = node.get(i);
      NodeState state = child.getState();
      if (state != null && state.getVisibility() == Visibility.SYSTEM || hasSystemDescendant(child)) {
        return true;
      }
    }
    return false;
  }

}
