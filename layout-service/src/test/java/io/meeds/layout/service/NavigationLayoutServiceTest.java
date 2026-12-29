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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.exoplatform.portal.mop.Visibility;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.State;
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
import org.exoplatform.services.resources.LocaleConfig;
import org.exoplatform.services.resources.LocaleConfigService;
import org.exoplatform.services.resources.ResourceBundleManager;
import org.exoplatform.web.WebAppController;
import org.exoplatform.web.controller.router.Router;

import io.meeds.layout.model.NavigationCreateModel;
import io.meeds.layout.model.NavigationItemUpdate;
import io.meeds.layout.model.NodeSchedule;
import io.meeds.layout.model.PageCreateModel;
import io.meeds.layout.model.PermissionUpdateModel;
import io.meeds.layout.model.NavigationUpdateModel;
import io.meeds.layout.model.NodeLabel;

@SpringBootTest(classes = { NavigationLayoutService.class })
@ExtendWith(MockitoExtension.class)
public class NavigationLayoutServiceTest {

  private static final String     TEST_USER = "testuser";

  private static final SiteKey    SITE_KEY  = SiteKey.portal("test");

  private static final SiteKey    SAME_NAME_GROUP_SITE_KEY = SiteKey.group("test");

  private static final PageKey    PAGE_KEY  = PageKey.parse("portal::test::test");

  @MockitoBean
  private NavigationService       navigationService;

  @MockitoBean
  private LayoutService           layoutService;

  @MockitoBean
  private PageLayoutService       pageLayoutService;

  @MockitoBean
  private DescriptionService      descriptionService;

  @MockitoBean
  private LayoutAclService        aclService;

  @MockitoBean
  private WebAppController        webController;

  @MockitoBean
  private ResourceBundleManager   resourceBundleManager;

  @MockitoBean
  private LocaleConfigService     localeConfigService;

  @MockitoBean
  private ListenerService         listenerService;

  @Mock
  private NodeData                parentNodeData;

  @Mock
  private NodeData                nodeData;

  @Mock
  private NodeState               nodeState;

  @Mock
  private PageContext             pageContext;

  @Mock
  private LocaleConfig            defaultLocaleConfig;

  @Autowired
  private NavigationLayoutService navigationLayoutService;

  @SuppressWarnings("unchecked")
  private NodeContext<NodeContext<Object>> newNodeContext() {
    return mock(NodeContext.class);
  }

  @Test
  public void createNode() throws IllegalAccessException, IllegalArgumentException, ObjectNotFoundException {
    NavigationCreateModel nodeModel = mock(NavigationCreateModel.class);
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.createNode(nodeModel, TEST_USER));
    when(navigationService.getNodeById(nodeModel.getParentNodeId())).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.createNode(nodeModel, TEST_USER));
    when(aclService.canEditNavigation(parentNodeData.getSiteKey(), TEST_USER)).thenReturn(true);
    when(nodeModel.getPageRef()).thenReturn(PAGE_KEY.format());
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.createNode(nodeModel, TEST_USER));

    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    when(nodeModel.isVisible()).thenReturn(true);
    when(nodeModel.isScheduled()).thenReturn(true);
    when(nodeModel.getStartScheduleDate()).thenReturn(3l);
    when(nodeModel.getEndScheduleDate()).thenReturn(2l);
    assertThrows(IllegalArgumentException.class, () -> navigationLayoutService.createNode(nodeModel, TEST_USER));

    when(nodeModel.getEndScheduleDate()).thenReturn(4l);
    assertThrows(IllegalArgumentException.class, () -> navigationLayoutService.createNode(nodeModel, TEST_USER));

    when(nodeModel.isPasteMode()).thenReturn(true);
    assertThrows(IllegalStateException.class, () -> navigationLayoutService.createNode(nodeModel, TEST_USER));

    when(navigationService.createNode(any(), any(), any(), any())).thenReturn(new NodeData[] { parentNodeData, nodeData });
    when(nodeData.getId()).thenReturn("36");
    when(navigationService.getNodeById(36l)).thenReturn(nodeData);
    assertNotNull(navigationLayoutService.createNode(nodeModel, TEST_USER));
  }

  /**
   * A created page carries its icon color, and its descriptions beside its names
   */
  @SuppressWarnings("unchecked")
  @Test
  public void createNodeStoresTheIconColorAndTheDescriptions() throws Exception {
    when(navigationService.getNodeById(3L)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    when(navigationService.createNode(any(), any(), any(), any())).thenReturn(new NodeData[] { parentNodeData, nodeData });
    when(nodeData.getId()).thenReturn("36");
    when(navigationService.getNodeById(36L)).thenReturn(nodeData);
    NavigationCreateModel nodeModel = new NavigationCreateModel();
    nodeModel.setParentNodeId(3L);
    nodeModel.setNodeId("teams");
    nodeModel.setNodeLabel("Teams");
    nodeModel.setVisible(true);
    nodeModel.setIconColor("#1A2B3C");
    nodeModel.setLabels(Map.of("en", "Teams", "fr", "Équipes"));
    nodeModel.setDescriptions(Map.of("fr", "Nos équipes"));

    navigationLayoutService.createNode(nodeModel, TEST_USER);

    ArgumentCaptor<NodeState> state = ArgumentCaptor.forClass(NodeState.class);
    verify(navigationService).createNode(eq(3L), any(), eq("teams"), state.capture());
    assertEquals("#1A2B3C", state.getValue().getIconColor());
    ArgumentCaptor<Map<Locale, State>> translations = ArgumentCaptor.forClass(Map.class);
    verify(descriptionService).setDescriptions(eq("36"), translations.capture());
    assertEquals(2, translations.getValue().size());
    assertState("Teams", null, translations.getValue().get(Locale.ENGLISH));
    assertState("Équipes", "Nos équipes", translations.getValue().get(Locale.FRENCH));
  }

  @Test
  public void createDraftNode() throws IllegalAccessException, ObjectNotFoundException {
    when(nodeData.getId()).thenReturn("2");
    when(nodeData.getParentId()).thenReturn("3");
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(localeConfigService.getDefaultLocaleConfig()).thenReturn(defaultLocaleConfig);
    when(defaultLocaleConfig.getLocale()).thenReturn(Locale.FRENCH);

    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.createDraftNode(2l, TEST_USER));

    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.createDraftNode(2l, TEST_USER));

    when(aclService.canViewNavigation(SITE_KEY, PAGE_KEY, TEST_USER)).thenReturn(true);
    PageKey clonedPageKey = PageKey.parse("portal::test::test_clone");
    when(pageLayoutService.clonePage(PAGE_KEY, TEST_USER, TEST_USER)).thenReturn(clonedPageKey);
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.createDraftNode(2l, TEST_USER));

    when(navigationService.getNodeById(3l)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.createDraftNode(2l, TEST_USER));

    when(aclService.canEditNavigation(parentNodeData.getSiteKey(), TEST_USER)).thenReturn(true);
    NodeData clonedNodeData = mock(NodeData.class);
    PageContext clonedPageContext = mock(PageContext.class);
    when(layoutService.getPageContext(argThat(k -> k.format().equals(clonedPageKey.format())))).thenReturn(clonedPageContext);
    when(clonedPageContext.getKey()).thenReturn(clonedPageKey);
    when(navigationService.getNodeById(36l)).thenReturn(clonedNodeData);
    when(navigationService.createNode(any(), any(), any(), any())).thenReturn(new NodeData[] { parentNodeData, nodeData });
    navigationLayoutService.createDraftNode(2l, TEST_USER);
    verify(navigationService).createNode(any(), any(), any(), any());
  }

  @Test
  public void updateNode() {
    NavigationUpdateModel nodeModel = mock(NavigationUpdateModel.class);
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.updateNode(2, nodeModel, TEST_USER));
    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.updateNode(2, nodeModel, TEST_USER));
    when(aclService.canEditNavigation(nodeData.getSiteKey(), TEST_USER)).thenReturn(true);
    when(nodeModel.getPageRef()).thenReturn(PAGE_KEY.format());
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.updateNode(2, nodeModel, TEST_USER));

    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    when(nodeModel.isVisible()).thenReturn(true);
    when(nodeModel.isScheduled()).thenReturn(true);
    when(nodeModel.getStartScheduleDate()).thenReturn(3l);
    when(nodeModel.getEndScheduleDate()).thenReturn(2l);
    assertThrows(IllegalArgumentException.class, () -> navigationLayoutService.updateNode(2, nodeModel, TEST_USER));

    when(nodeModel.getEndScheduleDate()).thenReturn(4l);
    assertThrows(IllegalArgumentException.class, () -> navigationLayoutService.updateNode(2, nodeModel, TEST_USER));

    when(nodeModel.getStartScheduleDate()).thenReturn(null);
    when(nodeModel.getEndScheduleDate()).thenReturn(null);

    when(nodeData.getId()).thenReturn("2");
    assertDoesNotThrow(() -> navigationLayoutService.updateNode(2, nodeModel, TEST_USER));
    verify(navigationService).updateNode(any(), any());
  }

  @Test
  public void deleteNode() {
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.deleteNode(2, 0, TEST_USER));
    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.deleteNode(2, 0, TEST_USER));
    when(aclService.canEditNavigation(nodeData.getSiteKey(), TEST_USER)).thenReturn(true);
    assertDoesNotThrow(() -> navigationLayoutService.deleteNode(2, 10, TEST_USER));
    verify(navigationService, never()).deleteNode(2l);

    assertDoesNotThrow(() -> navigationLayoutService.deleteNode(2, 0l, TEST_USER));
    verify(navigationService, atLeast(1)).deleteNode(2l);

    when(nodeState.getVisibility()).thenReturn(Visibility.SYSTEM);
    when(nodeData.getState()).thenReturn(nodeState);
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.deleteNode(2, 0, TEST_USER));
  }

  @SuppressWarnings("unchecked")
  @Test
  public void deleteNodeUnindexesPageWhenNoLongerReachable() throws ObjectNotFoundException, IllegalAccessException {
    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);

    NodeContext<NodeContext<Object>> root = mock(NodeContext.class);
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    when(root.getState()).thenReturn(null);
    when(root.getNodeCount()).thenReturn(0);

    Page page = mock(Page.class);
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);

    navigationLayoutService.deleteNode(2, 0, TEST_USER);

    verify(listenerService).broadcast(NavigationLayoutService.PAGE_UNREACHABLE_EVENT, navigationLayoutService, page);
  }

  @SuppressWarnings("unchecked")
  @Test
  public void deleteNodeUnindexesPagesOfTheDeletedSubtree() throws ObjectNotFoundException, IllegalAccessException {
    // Deleting a node cascades to its descendants, so their pages have to be
    // unindexed too, not just the deleted node's own page.
    PageKey childPageKey = PageKey.parse("portal::test::child");
    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);

    NodeContext<NodeContext<Object>> rootBefore = mock(NodeContext.class);
    NodeContext<NodeContext<Object>> deletedNode = mock(NodeContext.class);
    NodeContext<NodeContext<Object>> childNode = mock(NodeContext.class);
    NodeState childState = mock(NodeState.class);
    when(rootBefore.getNodeCount()).thenReturn(1);
    when(rootBefore.get(0)).thenReturn(deletedNode);
    when(deletedNode.getId()).thenReturn("2");
    when(deletedNode.getState()).thenReturn(nodeState);
    when(deletedNode.getNodeCount()).thenReturn(1);
    when(deletedNode.get(0)).thenReturn(childNode);
    when(childNode.getState()).thenReturn(childState);
    when(childState.getPageRef()).thenReturn(childPageKey);
    when(childNode.getNodeCount()).thenReturn(0);

    // The subtree is collected from the tree as it stands before the deletion;
    // the reachability checks that follow see the tree without it.
    NodeContext<NodeContext<Object>> rootAfter = mock(NodeContext.class);
    when(rootAfter.getState()).thenReturn(null);
    when(rootAfter.getNodeCount()).thenReturn(0);
    when(navigationService.loadNode(SITE_KEY)).thenReturn(rootBefore, rootAfter);

    Page page = mock(Page.class);
    Page childPage = mock(Page.class);
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
    when(layoutService.getPage(childPageKey)).thenReturn(childPage);

    navigationLayoutService.deleteNode(2, 0, TEST_USER);

    verify(listenerService).broadcast(NavigationLayoutService.PAGE_UNREACHABLE_EVENT, navigationLayoutService, page);
    verify(listenerService).broadcast(NavigationLayoutService.PAGE_UNREACHABLE_EVENT, navigationLayoutService, childPage);
    // Reachability of every page of the subtree is checked against a single
    // tree load, not one load per page: once to collect the subtree before
    // the deletion, once to check what's still reachable afterwards
    verify(navigationService, times(2)).loadNode(SITE_KEY);
  }

  @SuppressWarnings("unchecked")
  @Test
  public void deleteNodeDoesNotUnindexPageWhenStillReachableFromAnotherNode() throws ObjectNotFoundException, IllegalAccessException {
    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);

    NodeContext<NodeContext<Object>> root = mock(NodeContext.class);
    NodeContext<NodeContext<Object>> otherChild = mock(NodeContext.class);
    NodeState otherState = mock(NodeState.class);
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    when(root.getState()).thenReturn(null);
    when(root.getNodeCount()).thenReturn(1);
    when(root.get(0)).thenReturn(otherChild);
    when(otherChild.getState()).thenReturn(otherState);
    when(otherState.getPageRef()).thenReturn(PAGE_KEY);

    navigationLayoutService.deleteNode(2, 0, TEST_USER);

    verify(listenerService, never()).broadcast(any(), any(), any());
  }

  @SuppressWarnings("unchecked")
  @Test
  public void getReachablePagesWalksTheWholeNavigationOfTheSite() {
    NodeContext<NodeContext<Object>> root = mock(NodeContext.class);
    NodeContext<NodeContext<Object>> child = mock(NodeContext.class);
    NodeContext<NodeContext<Object>> grandChild = mock(NodeContext.class);
    NodeState childState = mock(NodeState.class);
    NodeState grandChildState = mock(NodeState.class);
    PageKey grandChildPageKey = SITE_KEY.page("grandChild");
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    when(root.getNodeCount()).thenReturn(1);
    when(root.get(0)).thenReturn(child);
    when(child.getState()).thenReturn(childState);
    when(childState.getPageRef()).thenReturn(PAGE_KEY);
    when(child.getNodeCount()).thenReturn(1);
    when(child.get(0)).thenReturn(grandChild);
    when(grandChild.getState()).thenReturn(grandChildState);
    when(grandChildState.getPageRef()).thenReturn(grandChildPageKey);

    assertEquals(Set.of(PAGE_KEY, grandChildPageKey), navigationLayoutService.getReachablePages(SITE_KEY));
  }

  @Test
  public void createNodeReindexesTheReferencedPage() throws ObjectNotFoundException, IllegalAccessException {
    // A page becomes searchable the moment a node points at it: without this,
    // a page whose blocks were unindexed when their last node was deleted
    // would never come back into the index when a new node is created for it
    NavigationCreateModel nodeModel = mock(NavigationCreateModel.class);
    when(navigationService.getNodeById(nodeModel.getParentNodeId())).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    when(nodeModel.getPageRef()).thenReturn(PAGE_KEY.format());
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    when(pageContext.getKey()).thenReturn(PAGE_KEY);
    when(aclService.canViewPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(nodeData.getId()).thenReturn("2");
    when(navigationService.createNode(anyLong(), any(), any(), any())).thenReturn(new NodeData[] { parentNodeData, nodeData });

    navigationLayoutService.createNode(nodeModel, TEST_USER);

    verify(listenerService).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, PAGE_KEY.format());
  }

  @Test
  public void createNodeDoesNotReindexADraftNode() throws ObjectNotFoundException, IllegalAccessException {
    // Draft pages are never indexed, so a draft node must not queue any work
    NavigationCreateModel nodeModel = mock(NavigationCreateModel.class);
    when(navigationService.getNodeById(nodeModel.getParentNodeId())).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    when(nodeModel.getPageRef()).thenReturn(PAGE_KEY.format());
    when(nodeModel.isDraft()).thenReturn(true);
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    when(pageContext.getKey()).thenReturn(PAGE_KEY);
    when(aclService.canViewPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(nodeData.getId()).thenReturn("2");
    when(navigationService.createNode(anyLong(), any(), any(), any())).thenReturn(new NodeData[] { parentNodeData, nodeData });

    navigationLayoutService.createNode(nodeModel, TEST_USER);

    verify(listenerService, never()).broadcast(any(), any(), any());
  }

  @Test
  public void updateNodeReindexesTheNewlyReferencedPageAndUnindexesTheAbandonedOne() throws ObjectNotFoundException,
                                                                                    IllegalAccessException {
    // Re-pointing a node to another page makes the new one reachable at this
    // URI, and can leave the previous one with no node leading to it at all —
    // its indexed content block would otherwise keep a pagePath that now
    // serves a different page.
    PageKey newPageKey = PageKey.parse("portal::test::new");
    NavigationUpdateModel nodeModel = mock(NavigationUpdateModel.class);
    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    when(nodeData.getId()).thenReturn("2");
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    when(nodeModel.getPageRef()).thenReturn(newPageKey.format());
    when(layoutService.getPageContext(newPageKey)).thenReturn(pageContext);
    when(pageContext.getKey()).thenReturn(newPageKey);
    when(aclService.canViewPage(newPageKey, TEST_USER)).thenReturn(true);

    // Nothing points to the abandoned page anymore
    NodeContext<NodeContext<Object>> root = newNodeContext();
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    when(root.getState()).thenReturn(null);
    when(root.getNodeCount()).thenReturn(0);
    Page abandonedPage = mock(Page.class);
    when(layoutService.getPage(PAGE_KEY)).thenReturn(abandonedPage);

    navigationLayoutService.updateNode(2, nodeModel, TEST_USER);

    verify(listenerService).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, newPageKey.format());
    verify(listenerService).broadcast(NavigationLayoutService.PAGE_UNREACHABLE_EVENT,
                                      navigationLayoutService,
                                      abandonedPage);
  }

  @Test
  public void updateNodeDoesNotReindexAnythingWhenThePageReferenceIsUnchanged() throws ObjectNotFoundException,
                                                                               IllegalAccessException {
    // A node's name is the only part of its URI it owns, and nothing here can
    // change it (NavigationUpdateModel carries no name), so a label/icon edit
    // moves no page and must not re-index the whole subtree
    NavigationUpdateModel nodeModel = mock(NavigationUpdateModel.class);
    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    when(nodeData.getId()).thenReturn("2");
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    when(nodeModel.getPageRef()).thenReturn(PAGE_KEY.format());
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    when(pageContext.getKey()).thenReturn(PAGE_KEY);
    when(nodeModel.getNodeLabel()).thenReturn("A brand new label");

    navigationLayoutService.updateNode(2, nodeModel, TEST_USER);

    verify(listenerService, never()).broadcast(any(), any(), any());
    verify(navigationService, never()).loadNode(SITE_KEY);
  }

  @Test
  public void moveNodeReindexesPagesOfTheMovedSubtree() throws ObjectNotFoundException, IllegalAccessException {
    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    when(nodeData.getParentId()).thenReturn("55");
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(navigationService.getNodeById(55l)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);

    NodeContext<NodeContext<Object>> root = newNodeContext();
    NodeContext<NodeContext<Object>> movedNode = newNodeContext();
    NodeState movedState = mock(NodeState.class);
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    when(root.getNodeCount()).thenReturn(1);
    when(root.get(0)).thenReturn(movedNode);
    when(movedNode.getId()).thenReturn("2");
    when(movedNode.getState()).thenReturn(movedState);
    when(movedState.getPageRef()).thenReturn(PAGE_KEY);
    when(movedNode.getNodeCount()).thenReturn(0);

    navigationLayoutService.moveNode(2l, null, 4l, TEST_USER);

    verify(listenerService).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, PAGE_KEY.format());
  }

  @Test
  public void moveNodeAcrossSitesLooksTheSubtreeUpInTheDestinationSite() throws ObjectNotFoundException,
                                                                        IllegalAccessException {
    // The destination parent is allowed to belong to another site, the user
    // editing the navigation of both, and after the move the node is only
    // found in that site's tree, never in the one it came from
    SiteKey destinationSiteKey = SiteKey.portal("destination");
    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    when(nodeData.getParentId()).thenReturn("55");
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(navigationService.getNodeById(3l)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(destinationSiteKey);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.canEditNavigation(destinationSiteKey, TEST_USER)).thenReturn(true);

    NodeContext<NodeContext<Object>> destinationRoot = newNodeContext();
    NodeContext<NodeContext<Object>> movedNode = newNodeContext();
    NodeState movedState = mock(NodeState.class);
    when(navigationService.loadNode(destinationSiteKey)).thenReturn(destinationRoot);
    when(destinationRoot.getNodeCount()).thenReturn(1);
    when(destinationRoot.get(0)).thenReturn(movedNode);
    when(movedNode.getId()).thenReturn("2");
    when(movedNode.getState()).thenReturn(movedState);
    when(movedState.getPageRef()).thenReturn(PAGE_KEY);
    when(movedNode.getNodeCount()).thenReturn(0);

    navigationLayoutService.moveNode(2l, 3l, 4l, TEST_USER);

    verify(listenerService).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, PAGE_KEY.format());
    InOrder afterTheMove = inOrder(navigationService);
    afterTheMove.verify(navigationService).moveNode(2l, 55l, 3l, 4l);
    afterTheMove.verify(navigationService).loadNode(destinationSiteKey);
    afterTheMove.verify(navigationService, never()).loadNode(SITE_KEY);
  }

  /**
   * A caller who edits a site's navigation points a node only at a page they
   * may view, and a page they may not view is refused exactly as a page that
   * does not exist, so the answer does not tell whether its key exists
   */
  @Test
  public void updateNodeRefusesAPageTheCallerMayNotViewAsAPageThatDoesNotExist() throws Exception {
    PageKey hiddenKey = PageKey.parse("portal::test::hidden");
    PageKey missingKey = PageKey.parse("portal::test::missing");
    PageKey viewableKey = PageKey.parse("portal::test::viewable");
    existingPage(hiddenKey, false);
    existingPage(viewableKey, true);
    storedNode(2L, new NodeState.Builder().label("Team").pageRef(PAGE_KEY).visibility(Visibility.DISPLAYED).build());

    NavigationUpdateModel toHidden = new NavigationUpdateModel();
    toHidden.setPageRef(hiddenKey.format());
    NavigationUpdateModel toMissing = new NavigationUpdateModel();
    toMissing.setPageRef(missingKey.format());
    ObjectNotFoundException refused = assertThrows(ObjectNotFoundException.class,
                                                   () -> navigationLayoutService.updateNode(2L, toHidden, TEST_USER));
    ObjectNotFoundException missing = assertThrows(ObjectNotFoundException.class,
                                                   () -> navigationLayoutService.updateNode(2L, toMissing, TEST_USER));
    assertEquals(String.format(NavigationLayoutService.PAGE_NOT_FOUND_MESSAGE, hiddenKey.format()), refused.getMessage());
    assertEquals(missing.getMessage().replace(missingKey.format(), "KEY"), refused.getMessage().replace(hiddenKey.format(), "KEY"));
    verify(navigationService, never()).updateNode(anyLong(), any());
    verify(descriptionService, never()).setDescriptions(any(), any());
    verify(listenerService, never()).broadcast(any(), any(), any());

    // a page the caller may view is pointed at as before
    NavigationUpdateModel toViewable = new NavigationUpdateModel();
    toViewable.setPageRef(viewableKey.format());
    toViewable.setNodeLabel("Team");
    navigationLayoutService.updateNode(2L, toViewable, TEST_USER);
    ArgumentCaptor<NodeState> states = ArgumentCaptor.forClass(NodeState.class);
    verify(navigationService).updateNode(eq(2L), states.capture());
    assertEquals(viewableKey, states.getValue().getPageRef());
  }

  /**
   * The page a node already points at is not chosen by the update: the edit
   * of its label or icon goes through for an editor who may not view that page
   */
  @Test
  public void updateNodeKeepsThePageTheNodeAlreadyPointsAtWhateverTheViewRight() throws Exception {
    existingPage(PAGE_KEY, false);
    storedNode(2L, new NodeState.Builder().label("Team").pageRef(PAGE_KEY).visibility(Visibility.DISPLAYED).build());
    NavigationUpdateModel relabel = new NavigationUpdateModel();
    relabel.setPageRef(PAGE_KEY.format());
    relabel.setNodeLabel("Renamed");
    relabel.setLabels(Map.of("en", "Renamed"));
    relabel.setVisible(true);

    navigationLayoutService.updateNode(2L, relabel, TEST_USER);

    ArgumentCaptor<NodeState> states = ArgumentCaptor.forClass(NodeState.class);
    verify(navigationService).updateNode(eq(2L), states.capture());
    assertEquals(PAGE_KEY, states.getValue().getPageRef());
    assertEquals("Renamed", states.getValue().getLabel());
  }

  @Test
  public void createNodeRefusesAPageTheCallerMayNotViewAsAPageThatDoesNotExist() throws Exception {
    PageKey hiddenKey = PageKey.parse("portal::test::hidden");
    PageKey missingKey = PageKey.parse("portal::test::missing");
    PageKey viewableKey = PageKey.parse("portal::test::viewable");
    existingPage(hiddenKey, false);
    existingPage(viewableKey, true);
    when(navigationService.getNodeById(3L)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    NavigationCreateModel toHidden = new NavigationCreateModel();
    toHidden.setParentNodeId(3L);
    toHidden.setNodeId("team");
    toHidden.setPageRef(hiddenKey.format());
    NavigationCreateModel toMissing = new NavigationCreateModel();
    toMissing.setParentNodeId(3L);
    toMissing.setNodeId("team");
    toMissing.setPageRef(missingKey.format());

    ObjectNotFoundException refused = assertThrows(ObjectNotFoundException.class,
                                                   () -> navigationLayoutService.createNode(toHidden, TEST_USER));
    ObjectNotFoundException missing = assertThrows(ObjectNotFoundException.class,
                                                   () -> navigationLayoutService.createNode(toMissing, TEST_USER));
    assertEquals(String.format(NavigationLayoutService.PAGE_NOT_FOUND_MESSAGE, hiddenKey.format()), refused.getMessage());
    assertEquals(missing.getMessage().replace(missingKey.format(), "KEY"), refused.getMessage().replace(hiddenKey.format(), "KEY"));

    // the draft and paste flags a client sends do not lift the rule
    toHidden.setDraft(true);
    toHidden.setPasteMode(true);
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.createNode(toHidden, TEST_USER));
    verify(navigationService, never()).createNode(any(), any(), any(), any());

    // a page the caller may view is pointed at as before
    NodeData created = mock(NodeData.class);
    lenient().when(created.getId()).thenReturn("99");
    when(navigationService.createNode(any(), any(), any(), any())).thenReturn(new NodeData[] { parentNodeData, created });
    when(navigationService.getNodeById(99L)).thenReturn(created);
    toHidden.setPageRef(viewableKey.format());
    assertEquals(created, navigationLayoutService.createNode(toHidden, TEST_USER));
    ArgumentCaptor<NodeState> states = ArgumentCaptor.forClass(NodeState.class);
    verify(navigationService).createNode(eq(3L), any(), eq("team"), states.capture());
    assertEquals(viewableKey, states.getValue().getPageRef());
  }

  /**
   * The tool's creation points an item at an existing page the caller names,
   * which needs the view right, or at the page it creates itself, which the
   * caller may give permissions that leave them no view right on
   */
  @Test
  public void createNodeWithPageChecksTheExistingPageAndNotThePageItCreates() throws Exception {
    PageKey hiddenKey = PageKey.parse("portal::test::hidden");
    PageKey createdKey = PageKey.parse("portal::test::team_1");
    existingPage(hiddenKey, false);
    PageContext createdContext = existingPage(createdKey, false);
    parentWithChildren(new ArrayList<>());
    when(navigationService.getNodeById(3L)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(parentNodeData.getId()).thenReturn("3");
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    NavigationCreateModel nodeModel = new NavigationCreateModel();
    nodeModel.setParentNodeId(3L);
    nodeModel.setNodeLabel("Team");
    nodeModel.setNodeId("team");
    nodeModel.setPageRef(hiddenKey.format());

    ObjectNotFoundException refused = assertThrows(ObjectNotFoundException.class,
                                                   () -> navigationLayoutService.createNodeWithPage(nodeModel, null, TEST_USER));
    assertEquals(String.format(NavigationLayoutService.PAGE_NOT_FOUND_MESSAGE, hiddenKey.format()), refused.getMessage());
    verify(navigationService, never()).createNode(any(), any(), any(), any());
    verify(pageLayoutService, never()).createPage(any(), any());

    PageCreateModel pageModel = new PageCreateModel();
    pageModel.setPageName("team");
    when(pageLayoutService.createPage(pageModel, TEST_USER)).thenReturn(createdContext);
    NodeData created = mock(NodeData.class);
    lenient().when(created.getId()).thenReturn("99");
    when(navigationService.createNode(any(), any(), any(), any())).thenReturn(new NodeData[] { parentNodeData, created });
    when(navigationService.getNodeById(99L)).thenReturn(created);
    assertEquals(created, navigationLayoutService.createNodeWithPage(nodeModel, pageModel, TEST_USER));
    ArgumentCaptor<NodeState> states = ArgumentCaptor.forClass(NodeState.class);
    verify(navigationService).createNode(eq(3L), any(), eq("team"), states.capture());
    assertEquals(createdKey, states.getValue().getPageRef());
  }

  @Test
  public void updateNodeAndPagePermissionsRefusesAPageTheCallerMayNotViewBeforeWritingAnything() throws Exception {
    PageKey hiddenKey = PageKey.parse("portal::test::hidden");
    PageKey missingKey = PageKey.parse("portal::test::missing");
    existingPage(hiddenKey, false);
    existingPage(PAGE_KEY, false);
    storedNode(2L, new NodeState.Builder().label("Team").pageRef(PAGE_KEY).visibility(Visibility.DISPLAYED).build());

    NavigationItemUpdate toHidden = new NavigationItemUpdate();
    toHidden.setPageRef(hiddenKey.format());
    toHidden.setTarget("NEW_TAB");
    NavigationItemUpdate toMissing = new NavigationItemUpdate();
    toMissing.setPageRef(missingKey.format());
    ObjectNotFoundException refused = assertThrows(ObjectNotFoundException.class,
                                                   () -> navigationLayoutService.updateNodeAndPagePermissions(2L,
                                                                                                              toHidden,
                                                                                                              TEST_USER));
    ObjectNotFoundException missing = assertThrows(ObjectNotFoundException.class,
                                                   () -> navigationLayoutService.updateNodeAndPagePermissions(2L,
                                                                                                              toMissing,
                                                                                                              TEST_USER));
    assertEquals(String.format(NavigationLayoutService.PAGE_NOT_FOUND_MESSAGE, hiddenKey.format()), refused.getMessage());
    assertEquals(missing.getMessage().replace(missingKey.format(), "KEY"), refused.getMessage().replace(hiddenKey.format(), "KEY"));
    verify(navigationService, never()).updateNode(anyLong(), any());
    verify(descriptionService, never()).setDescriptions(any(), any());
    verify(pageLayoutService, never()).updatePageLink(any(), any(), any());
    verify(pageLayoutService, never()).updatePagePermissions(any(), any(), any());

    // the page the item already points at stays, whatever the view right on it
    NavigationItemUpdate sameTarget = new NavigationItemUpdate();
    sameTarget.setPageRef(PAGE_KEY.format());
    sameTarget.setTarget("NEW_TAB");
    navigationLayoutService.updateNodeAndPagePermissions(2L, sameTarget, TEST_USER);
    ArgumentCaptor<NodeState> states = ArgumentCaptor.forClass(NodeState.class);
    verify(navigationService).updateNode(eq(2L), states.capture());
    assertEquals(PAGE_KEY, states.getValue().getPageRef());
    assertEquals("NEW_TAB", states.getValue().getTarget());
  }

  /**
   * A node moved to another site is listed there with its pages: one the
   * caller may not view, at the node or under it, refuses the move as a node
   * the caller may not move, with no message that names a page
   */
  @Test
  public void moveNodeToAnotherSiteIsRefusedWhenAPageOfItsSubtreeCannotBeViewed() throws Exception {
    PageKey childKey = PageKey.parse("portal::test::child");
    SiteKey destinationSiteKey = SiteKey.portal("destination");
    existingPage(PAGE_KEY, true);
    existingPage(childKey, false);
    when(navigationService.getNodeById(2L)).thenReturn(nodeData);
    when(nodeData.getParentId()).thenReturn("55");
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(navigationService.getNodeById(3L)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(destinationSiteKey);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.canEditNavigation(destinationSiteKey, TEST_USER)).thenReturn(true);
    NodeContext<NodeContext<Object>> root = newNodeContext();
    NodeContext<NodeContext<Object>> moved = newNodeContext();
    NodeContext<NodeContext<Object>> child = newNodeContext();
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    when(root.getNodeCount()).thenReturn(1);
    when(root.get(0)).thenReturn(moved);
    when(moved.getId()).thenReturn("2");
    when(moved.getState()).thenReturn(new NodeState.Builder().pageRef(PAGE_KEY).build());
    when(moved.getNodeCount()).thenReturn(1);
    when(moved.get(0)).thenReturn(child);
    when(child.getState()).thenReturn(new NodeState.Builder().pageRef(childKey).build());
    when(child.getNodeCount()).thenReturn(0);

    IllegalAccessException refused = assertThrows(IllegalAccessException.class,
                                                  () -> navigationLayoutService.moveNode(2L, 3L, 4L, TEST_USER));
    assertNull(refused.getMessage());
    verify(navigationService, never()).moveNode(anyLong(), anyLong(), anyLong(), any());

    // the node's own page is checked as well
    when(aclService.canViewPage(childKey, TEST_USER)).thenReturn(true);
    when(aclService.canViewPage(PAGE_KEY, TEST_USER)).thenReturn(false);
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.moveNode(2L, 3L, 4L, TEST_USER));
    verify(navigationService, never()).moveNode(anyLong(), anyLong(), anyLong(), any());

    // the same move goes through once the caller may view every page
    when(aclService.canViewPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    navigationLayoutService.moveNode(2L, 3L, 4L, TEST_USER);
    verify(navigationService).moveNode(2L, 55L, 3L, 4L);
  }

  /**
   * The node's own page is read from its stored state as well as from the
   * site's tree, so a tree that does not hold the node leaves the check open
   * on nothing
   */
  @Test
  public void moveNodeToAnotherSiteChecksTheNodesOwnPageWhateverTheTreeHolds() throws Exception {
    SiteKey destinationSiteKey = SiteKey.portal("destination");
    existingPage(PAGE_KEY, false);
    when(navigationService.getNodeById(2L)).thenReturn(nodeData);
    when(nodeData.getParentId()).thenReturn("55");
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(navigationService.getNodeById(3L)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(destinationSiteKey);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.canEditNavigation(destinationSiteKey, TEST_USER)).thenReturn(true);

    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.moveNode(2L, 3L, 4L, TEST_USER));
    verify(navigationService, never()).moveNode(anyLong(), anyLong(), anyLong(), any());
  }

  /**
   * A draft node is listed to no one, its page included: another editor's
   * leftover draft under the moved node, and what it holds, does not refuse
   * the move, whereas a page of the live subtree still does
   */
  @Test
  public void moveNodeToAnotherSiteDoesNotCheckTheDraftNodesOfItsSubtree() throws Exception {
    PageKey draftKey = PageKey.parse("portal::test::team_draft_jane");
    PageKey draftChildKey = PageKey.parse("portal::test::team_draft_jane_child");
    SiteKey destinationSiteKey = SiteKey.portal("destination");
    existingPage(PAGE_KEY, true);
    existingPage(draftKey, false);
    existingPage(draftChildKey, false);
    when(navigationService.getNodeById(2L)).thenReturn(nodeData);
    when(nodeData.getParentId()).thenReturn("55");
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(navigationService.getNodeById(3L)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(destinationSiteKey);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.canEditNavigation(destinationSiteKey, TEST_USER)).thenReturn(true);
    NodeContext<NodeContext<Object>> root = newNodeContext();
    NodeContext<NodeContext<Object>> moved = newNodeContext();
    NodeContext<NodeContext<Object>> draft = newNodeContext();
    NodeContext<NodeContext<Object>> underDraft = newNodeContext();
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    when(root.getNodeCount()).thenReturn(1);
    when(root.get(0)).thenReturn(moved);
    when(moved.getId()).thenReturn("2");
    when(moved.getState()).thenReturn(new NodeState.Builder().pageRef(PAGE_KEY).build());
    when(moved.getNodeCount()).thenReturn(1);
    when(moved.get(0)).thenReturn(draft);
    when(draft.getName()).thenReturn("team_draft_jane");
    when(draft.getState()).thenReturn(new NodeState.Builder().pageRef(draftKey).visibility(Visibility.DRAFT).build());
    lenient().when(draft.getNodeCount()).thenReturn(1);
    lenient().when(draft.get(0)).thenReturn(underDraft);
    lenient().when(underDraft.getState()).thenReturn(new NodeState.Builder().pageRef(draftChildKey).build());
    lenient().when(underDraft.getNodeCount()).thenReturn(0);

    navigationLayoutService.moveNode(2L, 3L, 4L, TEST_USER);

    verify(navigationService).moveNode(2L, 55L, 3L, 4L);
    verify(aclService).canViewPage(PAGE_KEY, TEST_USER);
    verify(aclService, never()).canViewPage(eq(draftKey), any());
    verify(aclService, never()).canViewPage(eq(draftChildKey), any());
  }

  /**
   * Only a node stored as a draft, with the draft marker in its name, is
   * skipped: a regular node named like a draft, which a caller of createNode
   * can create, is walked and its page refuses the move as any other
   */
  @Test
  public void moveNodeToAnotherSiteSkipsOnlyANodeStoredAsADraftWhoseNameCarriesTheMarker() throws Exception {
    PageKey hiddenKey = PageKey.parse("portal::test::team_hidden");
    SiteKey destinationSiteKey = SiteKey.portal("destination");
    existingPage(PAGE_KEY, true);
    existingPage(hiddenKey, false);
    when(navigationService.getNodeById(2L)).thenReturn(nodeData);
    when(nodeData.getParentId()).thenReturn("55");
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(navigationService.getNodeById(3L)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(destinationSiteKey);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.canEditNavigation(destinationSiteKey, TEST_USER)).thenReturn(true);
    NodeContext<NodeContext<Object>> root = newNodeContext();
    NodeContext<NodeContext<Object>> moved = newNodeContext();
    NodeContext<NodeContext<Object>> child = newNodeContext();
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    when(root.getNodeCount()).thenReturn(1);
    when(root.get(0)).thenReturn(moved);
    when(moved.getId()).thenReturn("2");
    when(moved.getState()).thenReturn(new NodeState.Builder().pageRef(PAGE_KEY).build());
    when(moved.getNodeCount()).thenReturn(1);
    when(moved.get(0)).thenReturn(child);
    lenient().when(child.getNodeCount()).thenReturn(0);

    // displayed, named like a draft: walked, its page refuses the move
    lenient().when(child.getName()).thenReturn("x_draft_y");
    when(child.getState()).thenReturn(new NodeState.Builder().pageRef(hiddenKey).visibility(Visibility.DISPLAYED).build());
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.moveNode(2L, 3L, 4L, TEST_USER));
    verify(navigationService, never()).moveNode(anyLong(), anyLong(), anyLong(), any());

    // stored as a draft, named with no marker: walked as well
    lenient().when(child.getName()).thenReturn("x_y");
    when(child.getState()).thenReturn(new NodeState.Builder().pageRef(hiddenKey).visibility(Visibility.DRAFT).build());
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.moveNode(2L, 3L, 4L, TEST_USER));
    verify(navigationService, never()).moveNode(anyLong(), anyLong(), anyLong(), any());

    // stored as a draft and named so: skipped, the move goes through
    lenient().when(child.getName()).thenReturn("x_draft_y");
    navigationLayoutService.moveNode(2L, 3L, 4L, TEST_USER);
    verify(navigationService).moveNode(2L, 55L, 3L, 4L);
  }

  @Test
  public void moveNodeInsideASiteAndAPageThatNoLongerExistsAreNotCheckedForTheViewRight() throws Exception {
    PageKey deletedKey = PageKey.parse("portal::test::deleted");
    SiteKey destinationSiteKey = SiteKey.portal("destination");
    existingPage(PAGE_KEY, false);
    when(navigationService.getNodeById(2L)).thenReturn(nodeData);
    when(nodeData.getParentId()).thenReturn("55");
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(navigationService.getNodeById(55L)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);

    navigationLayoutService.moveNode(2L, null, 4L, TEST_USER);
    verify(navigationService).moveNode(2L, 55L, 55L, 4L);
    verify(aclService, never()).canViewPage(any(), any());

    // another site: a dangling reference tells nothing, the move goes on
    when(nodeState.getPageRef()).thenReturn(deletedKey);
    when(navigationService.getNodeById(3L)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(destinationSiteKey);
    when(aclService.canEditNavigation(destinationSiteKey, TEST_USER)).thenReturn(true);
    navigationLayoutService.moveNode(2L, 3L, 4L, TEST_USER);
    verify(navigationService).moveNode(2L, 55L, 3L, 4L);
  }

  @Test
  public void undoDeleteNode() throws IllegalAccessException, ObjectNotFoundException {
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.deleteNode(2, 0, TEST_USER));
    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(aclService.canEditNavigation(nodeData.getSiteKey(), TEST_USER)).thenReturn(true);
    navigationLayoutService.deleteNode(2, 10, TEST_USER);
    verify(navigationService, never()).deleteNode(2l);
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.undoDeleteNode(2, "anotherUser"));
    navigationLayoutService.undoDeleteNode(2, TEST_USER);
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.undoDeleteNode(2, TEST_USER));
  }

  @Test
  public void aNodeDeletedWithADelayIsDeletedWhenTheNodeStops() throws IllegalAccessException, ObjectNotFoundException {
    when(navigationService.getNodeById(5l)).thenReturn(nodeData);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    navigationLayoutService.deleteNode(5, 3600, TEST_USER);
    verify(navigationService, never()).deleteNode(5l);

    navigationLayoutService.deletePendingNodes();

    verify(navigationService).deleteNode(5l);
    // Deleted already: the undo is refused
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.undoDeleteNode(5, TEST_USER));
  }

  @Test
  public void aNodeWhoseDeletionIsUndoneIsNotDeletedWhenTheNodeStops() throws IllegalAccessException,
                                                                       ObjectNotFoundException {
    when(navigationService.getNodeById(6l)).thenReturn(nodeData);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    navigationLayoutService.deleteNode(6, 3600, TEST_USER);

    navigationLayoutService.undoDeleteNode(6, TEST_USER);
    navigationLayoutService.deletePendingNodes();

    verify(navigationService, never()).deleteNode(6l);
  }

  @Test
  public void aNodeDeletionRunningWhenTheNodeStopsEnds() throws Exception {
    when(navigationService.getNodeById(7l)).thenReturn(nodeData);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    CountDownLatch started = new CountDownLatch(1);
    AtomicBoolean ended = new AtomicBoolean();
    doAnswer(invocation -> {
      started.countDown();
      Thread.sleep(500);
      ended.set(true);
      return null;
    }).when(navigationService).deleteNode(7l);
    navigationLayoutService.deleteNode(7, 1, TEST_USER);
    assertTrue(started.await(10, TimeUnit.SECONDS));

    try {
      navigationLayoutService.destroy();

      assertTrue(ended.get());
    } finally {
      // The context is shared with the other tests
      navigationLayoutService.init();
    }
  }

  @Test
  public void moveNode() throws IllegalAccessException, ObjectNotFoundException {
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.moveNode(2l, 3l, 4l, TEST_USER));

    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    when(nodeData.getParentId()).thenReturn("55");
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.moveNode(2l, 3l, 4l, TEST_USER));

    when(navigationService.getNodeById(55l)).thenReturn(parentNodeData);
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.moveNode(2l, null, 4l, TEST_USER));

    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(aclService.canEditNavigation(parentNodeData.getSiteKey(), TEST_USER)).thenReturn(true);

    navigationLayoutService.moveNode(2l, null, 4l, TEST_USER);
    verify(navigationService).moveNode(2l, 55l, 55l, 4l);

    when(navigationService.getNodeById(3l)).thenReturn(parentNodeData);
    navigationLayoutService.moveNode(2l, 3l, 4l, TEST_USER);
    verify(navigationService).moveNode(2l, 55l, 3l, 4l);
  }

  @Test
  public void moveNodeNeedsTheRightToEditTheSiteOfTheMovedNode() {
    storedTrees();
    mayEdit(SAME_NAME_GROUP_SITE_KEY);

    // one refusal whatever the destination: another site, an absent node, the
    // node itself, a descendant, none
    for (Long destinationId : Arrays.asList(11L, 99L, 2L, 3L, null)) {
      assertThrows(IllegalAccessException.class,
                   () -> navigationLayoutService.moveNode(2L, destinationId, null, TEST_USER));
    }
    // the root of a site as well
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.moveNode(1L, 11L, null, TEST_USER));
    verifyNothingMoved();
  }

  @Test
  public void moveNodeNeedsTheRightToEditTheDestinationSite() {
    storedTrees();
    mayEdit(SITE_KEY);

    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.moveNode(2L, 11L, null, TEST_USER));
    verifyNothingMoved();
  }

  @Test
  public void moveNodeToAnotherSiteWithTheRightToEditBothSites() throws Exception {
    storedTrees();
    mayEdit(SITE_KEY);
    mayEdit(SAME_NAME_GROUP_SITE_KEY);

    navigationLayoutService.moveNode(2L, 11L, null, TEST_USER);

    verify(navigationService).moveNode(2L, 1L, 11L, null);
  }

  @Test
  public void moveNodeOfSystemVisibilityStaysInItsSite() throws Exception {
    storedTrees();
    storedNode(2L, 1L, SITE_KEY, Visibility.SYSTEM);
    mayEdit(SITE_KEY);
    mayEdit(SAME_NAME_GROUP_SITE_KEY);

    // the group site of the same name is another site
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.moveNode(2L, 11L, null, TEST_USER));
    verifyNothingMoved();

    navigationLayoutService.moveNode(2L, 5L, null, TEST_USER);
    verify(navigationService).moveNode(2L, 1L, 5L, null);
  }

  @Test
  public void moveNodeHoldingASystemNodeStaysInItsSite() throws Exception {
    storedTrees();
    mayEdit(SITE_KEY);
    mayEdit(SAME_NAME_GROUP_SITE_KEY);
    NodeContext<NodeContext<Object>> root = newNodeContext();
    NodeContext<NodeContext<Object>> moved = newNodeContext();
    NodeContext<NodeContext<Object>> child = newNodeContext();
    NodeContext<NodeContext<Object>> grandChild = newNodeContext();
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    when(root.getNodeCount()).thenReturn(1);
    when(root.get(0)).thenReturn(moved);
    when(moved.getId()).thenReturn("2");
    when(moved.getNodeCount()).thenReturn(1);
    when(moved.get(0)).thenReturn(child);
    when(child.getNodeCount()).thenReturn(1);
    when(child.get(0)).thenReturn(grandChild);
    when(grandChild.getState()).thenReturn(new NodeState.Builder().visibility(Visibility.SYSTEM).build());

    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.moveNode(2L, 11L, null, TEST_USER));
    verifyNothingMoved();

    navigationLayoutService.moveNode(2L, 5L, null, TEST_USER);
    verify(navigationService).moveNode(2L, 1L, 5L, null);
  }

  @Test
  public void moveNodeUnderItselfOrADescendantIsNotAccepted() throws Exception {
    storedTrees();
    mayEdit(SITE_KEY);

    for (Long destinationId : Arrays.asList(2L, 3L, 4L)) {
      IllegalArgumentException refused =
                                       assertThrows(IllegalArgumentException.class,
                                                    () -> navigationLayoutService.moveNode(2L,
                                                                                           destinationId,
                                                                                           null,
                                                                                           TEST_USER));
      assertEquals(NavigationLayoutService.NODE_MOVE_NOT_ACCEPTED, refused.getMessage());
    }
    verifyNothingMoved();

    // a node beside it, and the parent it is under, are destinations
    navigationLayoutService.moveNode(2L, 5L, null, TEST_USER);
    verify(navigationService).moveNode(2L, 1L, 5L, null);
    navigationLayoutService.moveNode(3L, 1L, 2L, TEST_USER);
    verify(navigationService).moveNode(3L, 2L, 1L, 2L);
  }

  @Test
  public void moveNodeInASiteWhoseRootIsItsOwnParent() {
    storedTrees();
    storedNode(1L, 1L, SITE_KEY);
    mayEdit(SITE_KEY);
    mayEdit(SAME_NAME_GROUP_SITE_KEY);

    for (Long destinationId : Arrays.asList(5L, 11L, null)) {
      assertThrows(IllegalArgumentException.class,
                   () -> navigationLayoutService.moveNode(1L, destinationId, null, TEST_USER));
    }
    verifyNothingMoved();

    assertTimeoutPreemptively(Duration.ofSeconds(10),
                              () -> navigationLayoutService.moveNode(2L, 5L, null, TEST_USER));
    verify(navigationService).moveNode(2L, 1L, 5L, null);
  }

  @Test
  public void moveNodeOfASiteRootIsNotAccepted() {
    storedTrees();
    mayEdit(SITE_KEY);

    for (Long destinationId : Arrays.asList(5L, null)) {
      IllegalArgumentException refused =
                                       assertThrows(IllegalArgumentException.class,
                                                    () -> navigationLayoutService.moveNode(1L,
                                                                                           destinationId,
                                                                                           null,
                                                                                           TEST_USER));
      assertEquals(NavigationLayoutService.NODE_MOVE_NOT_ACCEPTED, refused.getMessage());
    }
    verifyNothingMoved();
  }

  /**
   * Stores in the portal site the root 1, under it the node 2, with its child 3
   * and grandchild 4, and the node 5; in the group site of the same name the
   * root 10 and under it the node 11
   */
  private void storedTrees() {
    storedNode(1L, null, SITE_KEY);
    storedNode(2L, 1L, SITE_KEY);
    storedNode(3L, 2L, SITE_KEY);
    storedNode(4L, 3L, SITE_KEY);
    storedNode(5L, 1L, SITE_KEY);
    storedNode(10L, null, SAME_NAME_GROUP_SITE_KEY);
    storedNode(11L, 10L, SAME_NAME_GROUP_SITE_KEY);
  }

  private void storedNode(long id, Long parentId, SiteKey siteKey) {
    storedNode(id, parentId, siteKey, Visibility.DISPLAYED);
  }

  private void storedNode(long id, Long parentId, SiteKey siteKey, Visibility visibility) {
    NodeData node = new NodeData(parentId == null ? null : String.valueOf(parentId),
                                 String.valueOf(id),
                                 siteKey,
                                 "node" + id,
                                 new NodeState.Builder().visibility(visibility).build(),
                                 new String[0],
                                 null,
                                 0L);
    when(navigationService.getNodeById(id)).thenReturn(node);
  }

  private void mayEdit(SiteKey siteKey) {
    when(aclService.canEditNavigation(siteKey, TEST_USER)).thenReturn(true);
  }

  private void verifyNothingMoved() {
    verify(navigationService, never()).moveNode(any(), any(), any(), any());
  }

  @Test
  public void getNodeLabels() throws IllegalAccessException, ObjectNotFoundException {
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.getNodeLabels(2, TEST_USER));
    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(localeConfigService.getDefaultLocaleConfig()).thenReturn(defaultLocaleConfig);
    when(defaultLocaleConfig.getLocale()).thenReturn(Locale.FRENCH);

    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.getNodeLabels(2, TEST_USER));
    verify(descriptionService, never()).getDescriptions("2");

    when(aclService.canViewNavigation(SITE_KEY, PAGE_KEY, TEST_USER)).thenReturn(true);
    navigationLayoutService.getNodeLabels(2, TEST_USER);
    verify(descriptionService).getDescriptions("2");

    when(localeConfigService.getDefaultLocaleConfig()).thenReturn(defaultLocaleConfig);
    when(defaultLocaleConfig.getLocale()).thenReturn(Locale.FRENCH);

    LocaleConfig otherLocaleConfig = mock(LocaleConfig.class);
    when(otherLocaleConfig.getLocale()).thenReturn(Locale.ENGLISH);
    when(localeConfigService.getLocalConfigs()).thenReturn(Arrays.asList(defaultLocaleConfig, otherLocaleConfig));
    String nodeName = "testLabel";
    when(descriptionService.getDescriptions("2")).thenReturn(Collections.singletonMap(Locale.ENGLISH,
                                                                                      new State(nodeName, "testDescription")));

    NodeLabel nodeLabel = navigationLayoutService.getNodeLabels(2, TEST_USER);
    assertNotNull(nodeLabel);
    assertNotNull(nodeLabel.getLabels());
    assertEquals(defaultLocaleConfig.getLocale().toLanguageTag(), nodeLabel.getDefaultLanguage());
    assertEquals(2, nodeLabel.getSupportedLanguages().size());
    assertEquals(2, nodeLabel.getLabels().size());
    assertEquals(nodeName, nodeLabel.getLabels().get(defaultLocaleConfig.getLocale().toLanguageTag()));
    assertEquals(nodeName, nodeLabel.getLabels().get(otherLocaleConfig.getLocale().toLanguageTag()));
  }

  /**
   * A language that stores a description and no name leaves the names
   * synthesized from the node's label, and its description is answered
   */
  @Test
  public void getNodeLabelsSynthesizesNamesBesideADescriptionOnlyLanguage() throws Exception {
    when(navigationService.getNodeById(2L)).thenReturn(nodeData);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(new NodeState.Builder().label("Home").pageRef(PAGE_KEY).build());
    when(aclService.canViewNavigation(SITE_KEY, PAGE_KEY, TEST_USER)).thenReturn(true);
    when(localeConfigService.getDefaultLocaleConfig()).thenReturn(defaultLocaleConfig);
    when(defaultLocaleConfig.getLocale()).thenReturn(Locale.ENGLISH);
    LocaleConfig frenchConfig = mock(LocaleConfig.class);
    when(frenchConfig.getLocale()).thenReturn(Locale.FRENCH);
    when(localeConfigService.getLocalConfigs()).thenReturn(Arrays.asList(defaultLocaleConfig, frenchConfig));
    when(descriptionService.getDescriptions("2")).thenReturn(Map.of(Locale.FRENCH, new State(null, "Nos équipes")));

    NodeLabel nodeLabel = navigationLayoutService.getNodeLabels(2, TEST_USER);
    assertEquals(Map.of("en", "Home", "fr", "Home"), nodeLabel.getLabels());
    assertEquals(Map.of("fr", "Nos équipes"), nodeLabel.getDescriptions());
  }

  /**
   * A default language that stores no name takes its base language's, else
   * the English one, else the first language, by tag, that stores one
   */
  @Test
  public void getNodeLabelsGivesTheDefaultLanguageTheBaseElseTheEnglishElseTheFirstName() throws Exception {
    when(navigationService.getNodeById(2L)).thenReturn(nodeData);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(new NodeState.Builder().label("Home").pageRef(PAGE_KEY).build());
    when(aclService.canViewNavigation(SITE_KEY, PAGE_KEY, TEST_USER)).thenReturn(true);
    when(localeConfigService.getDefaultLocaleConfig()).thenReturn(defaultLocaleConfig);
    when(defaultLocaleConfig.getLocale()).thenReturn(Locale.FRENCH);
    when(localeConfigService.getLocalConfigs()).thenReturn(Arrays.asList(defaultLocaleConfig));
    Locale czech = Locale.forLanguageTag("cs");
    Locale arabic = Locale.forLanguageTag("ar");

    when(descriptionService.getDescriptions("2")).thenReturn(Map.of(czech, new State("Týmy", null), arabic, new State("Fira", null)));
    assertEquals("Fira", navigationLayoutService.getNodeLabels(2, TEST_USER).getLabels().get("fr"));

    when(descriptionService.getDescriptions("2")).thenReturn(Map.of(czech, new State("Týmy", null), Locale.ENGLISH, new State("Teams", null)));
    assertEquals("Teams", navigationLayoutService.getNodeLabels(2, TEST_USER).getLabels().get("fr"));
    // a regional default language takes its base language's name before the English one
    when(defaultLocaleConfig.getLocale()).thenReturn(Locale.forLanguageTag("ar-OM"));
    when(descriptionService.getDescriptions("2")).thenReturn(Map.of(arabic, new State("Fira", null), Locale.ENGLISH, new State("Teams", null)));
    assertEquals("Fira", navigationLayoutService.getNodeLabels(2, TEST_USER).getLabels().get("ar-OM"));
  }

  @SuppressWarnings("unchecked")
  @Test
  public void getNodeUri() throws IllegalAccessException, ObjectNotFoundException {
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.getNodeUri(2l, TEST_USER));
    when(navigationService.getNodeById(2l)).thenReturn(nodeData);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.getNodeUri(2l, TEST_USER));

    when(aclService.canViewNavigation(SITE_KEY, PAGE_KEY, TEST_USER)).thenReturn(true);
    Router router = mock(Router.class);
    when(webController.getRouter()).thenReturn(router);
    when(router.render(any(Map.class))).thenReturn("/test/en/uri?lang=en&lang=en");

    String nodeUri = navigationLayoutService.getNodeUri(2l, TEST_USER);
    assertEquals("/test/uri", nodeUri);
  }


  @Test
  public void createNodeWithPageAppliesTheDrawersNameRuleOutsideCreateNode() throws Exception {
    List<NodeContext<NodeContext<Object>>> children = new ArrayList<>(List.of(childContext("10", "home"),
                                                                              childContext("11", "team_draft_john"),
                                                                              childContext("12", "hidden")));
    parentWithChildren(children);
    NavigationCreateModel nodeModel = new NavigationCreateModel();
    nodeModel.setParentNodeId(3L);
    nodeModel.setNodeLabel("Team");

    nodeModel.setNodeId("team");
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.createNodeWithPage(nodeModel, null, TEST_USER));
    when(navigationService.getNodeById(3L)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(parentNodeData.getId()).thenReturn("3");
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.createNodeWithPage(nodeModel, null, TEST_USER));
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);

    for (String name : Arrays.asList(null, "", "our team", "équipe", "team/1", "x".repeat(201), "home", "hidden", "team_draft_john", "team_draft_x")) {
      nodeModel.setNodeId(name);
      assertEquals(NavigationLayoutService.NODE_NAME_NOT_ACCEPTED,
                   assertThrows(IllegalArgumentException.class,
                                () -> navigationLayoutService.createNodeWithPage(nodeModel, null, TEST_USER)).getMessage(),
                   String.valueOf(name));
    }
    verify(navigationService, never()).createNode(any(), any(), any(), any());
    verify(pageLayoutService, never()).createPage(any(), any());

    nodeModel.setNodeId("team");
    NodeData created = mock(NodeData.class);
    when(created.getId()).thenReturn("99");
    when(navigationService.createNode(any(), any(), any(), any())).thenReturn(new NodeData[] { parentNodeData, created });
    when(navigationService.getNodeById(99L)).thenReturn(created);
    assertEquals(created, navigationLayoutService.createNodeWithPage(nodeModel, null, TEST_USER));
    verify(navigationService).createNode(eq(3L), eq(12L), eq("team"), any());
    verify(pageLayoutService, never()).createPage(any(), any());

    children.clear();
    nodeModel.setPreviousNodeId(null);
    navigationLayoutService.createNodeWithPage(nodeModel, null, TEST_USER);
    verify(navigationService).createNode(eq(3L), isNull(), eq("team"), any());
  }

  @Test
  public void createNodeWithPageCreatesThePageFirstAndRemovesWhatIsLeftBehindWhenTheNodeFails() throws Exception {
    List<NodeContext<NodeContext<Object>>> children = new ArrayList<>(List.of(childContext("10", "home")));
    parentWithChildren(children);
    when(navigationService.getNodeById(3L)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(parentNodeData.getId()).thenReturn("3");
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    PageKey pageKey = PageKey.parse("portal::test::team_1");
    when(pageContext.getKey()).thenReturn(pageKey);
    when(layoutService.getPageContext(pageKey)).thenReturn(pageContext);
    PageCreateModel pageModel = new PageCreateModel();
    pageModel.setPageName("team");
    when(pageLayoutService.createPage(pageModel, TEST_USER)).thenReturn(pageContext);
    NavigationCreateModel nodeModel = new NavigationCreateModel();
    nodeModel.setParentNodeId(3L);
    nodeModel.setNodeLabel("Team");
    nodeModel.setNodeId("team");

    // a schedule refused is refused before the page is created
    long future = System.currentTimeMillis() + 3_600_000L;
    nodeModel.setVisible(true);
    nodeModel.setScheduled(true);
    nodeModel.setStartScheduleDate(1000L);
    nodeModel.setEndScheduleDate(future);
    assertEquals(NavigationLayoutService.SCHEDULE_START_PAST,
                 assertThrows(IllegalArgumentException.class,
                              () -> navigationLayoutService.createNodeWithPage(nodeModel, pageModel, TEST_USER)).getMessage());
    nodeModel.setStartScheduleDate(future);
    nodeModel.setEndScheduleDate(null);
    assertEquals(NavigationLayoutService.SCHEDULE_INCOMPLETE,
                 assertThrows(IllegalArgumentException.class,
                              () -> navigationLayoutService.createNodeWithPage(nodeModel, pageModel, TEST_USER)).getMessage());
    nodeModel.setVisible(false);
    nodeModel.setEndScheduleDate(future + 1000L);
    assertEquals(NavigationLayoutService.SCHEDULE_ON_HIDDEN_NODE,
                 assertThrows(IllegalArgumentException.class,
                              () -> navigationLayoutService.createNodeWithPage(nodeModel, pageModel, TEST_USER)).getMessage());
    verify(pageLayoutService, never()).createPage(any(), any());
    nodeModel.setScheduled(false);
    nodeModel.setStartScheduleDate(null);
    nodeModel.setEndScheduleDate(null);

    // the created page is gone before the node state is built: the page goes
    when(layoutService.getPageContext(pageKey)).thenReturn(null);
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.createNodeWithPage(nodeModel, pageModel, TEST_USER));
    verify(layoutService).remove(pageKey);
    verify(navigationService, never()).createNode(any(), any(), any(), any());
    when(layoutService.getPageContext(pageKey)).thenReturn(pageContext);

    // the node write fails before anything is stored: the page goes
    when(navigationService.createNode(any(), any(), any(), any())).thenThrow(new IllegalStateException("storage"));
    assertThrows(IllegalStateException.class, () -> navigationLayoutService.createNodeWithPage(nodeModel, pageModel, TEST_USER));
    assertEquals(SITE_KEY.getTypeName(), pageModel.getPageSiteType());
    assertEquals(SITE_KEY.getName(), pageModel.getPageSiteName());
    assertEquals(pageKey.format(), nodeModel.getPageRef());
    InOrder order = inOrder(pageLayoutService, navigationService, layoutService);
    order.verify(pageLayoutService).createPage(pageModel, TEST_USER);
    order.verify(navigationService).createNode(eq(3L), eq(10L), eq("team"), any());
    order.verify(layoutService).remove(pageKey);
    verify(navigationService, never()).deleteNode(any());
    verify(layoutService, times(2)).remove(pageKey);

    // the node is written and its labels fail: the node goes, by the id its
    // write returned, then the page; whatever else sits under the parent
    NodeData created = mock(NodeData.class);
    lenient().when(created.getId()).thenReturn("99");
    NodeContext<NodeContext<Object>> someoneElses = childContext("77", "team");
    lenient().when(someoneElses.getState()).thenReturn(new NodeState.Builder().label("Team").pageRef(pageKey).updatedDate(System.currentTimeMillis() + 60_000L).build());
    doAnswer(i -> {
      children.add(someoneElses);
      return new NodeData[] { parentNodeData, created };
    }).when(navigationService).createNode(any(), any(), any(), any());
    when(navigationService.getNodeById(99L)).thenReturn(created);
    lenient().when(navigationService.getNodeById(77L)).thenReturn(mock(NodeData.class));
    doThrow(new IllegalArgumentException("locale")).when(descriptionService).setDescriptions(eq("99"), any());
    assertThrows(IllegalArgumentException.class, () -> navigationLayoutService.createNodeWithPage(nodeModel, pageModel, TEST_USER));
    order = inOrder(navigationService, layoutService);
    order.verify(navigationService).deleteNode(99L);
    order.verify(layoutService).remove(pageKey);
    verify(layoutService, times(3)).remove(pageKey);
    verify(navigationService, never()).deleteNode(77L);
  }

  /**
   * Pins the node-labels pitfall: a writer outside the drawer merges over the
   * raw stored descriptions, never over the labels synthesized from the
   * navigation bundle, so a bundle-keyed node keeps its key on an icon-only
   * update and stored translations stay as they are unless one is given
   */
  @Test
  public void updateNodeAndPagePermissionsKeepsWhatIsNotGiven() throws Exception {
    NodeState stored = new NodeState.Builder().label("#{portal.classic.home}").pageRef(PAGE_KEY).visibility(Visibility.DISPLAYED).build();
    NodeData node = storedNode(2L, stored);
    when(descriptionService.getDescriptions("2")).thenReturn(null);
    lenient().when(localeConfigService.getDefaultLocaleConfig()).thenReturn(defaultLocaleConfig);
    lenient().when(defaultLocaleConfig.getLocale()).thenReturn(Locale.ENGLISH);
    ArgumentCaptor<NodeState> states = ArgumentCaptor.forClass(NodeState.class);
    @SuppressWarnings("unchecked")
    ArgumentCaptor<Map<Locale, State>> descriptions = ArgumentCaptor.forClass(Map.class);

    NavigationItemUpdate update = new NavigationItemUpdate();
    update.setIcon("fa-home");
    assertEquals(node, navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER));
    verify(navigationService).updateNode(eq(2L), states.capture());
    assertEquals("#{portal.classic.home}", states.getValue().getLabel());
    assertEquals("fa-home", states.getValue().getIcon());
    assertEquals(PAGE_KEY, states.getValue().getPageRef());
    assertEquals(Visibility.DISPLAYED, states.getValue().getVisibility());
    verify(descriptionService).setDescriptions(eq("2"), descriptions.capture());
    assertTrue(descriptions.getValue().isEmpty());
    verify(pageLayoutService, never()).updatePagePermissions(any(), any(), any());
    verify(pageLayoutService, never()).updatePageLink(any(), any(), any());
    verify(pageLayoutService, never()).createPage(any(), any());
    verify(listenerService, never()).broadcast(any(String.class), any(), any());

    when(descriptionService.getDescriptions("2")).thenReturn(new HashMap<>(Map.of(Locale.ENGLISH,
                                                                                  new State("Home", null),
                                                                                  Locale.FRENCH,
                                                                                  new State("Accueil", null))));
    update = new NavigationItemUpdate();
    update.setLabels(new HashMap<>(Map.of("fr", "Maison")));
    navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER);
    verify(descriptionService, times(2)).setDescriptions(eq("2"), descriptions.capture());
    assertEquals(Set.of(Locale.ENGLISH, Locale.FRENCH), descriptions.getValue().keySet());
    assertEquals("Home", descriptions.getValue().get(Locale.ENGLISH).getName());
    assertEquals("Maison", descriptions.getValue().get(Locale.FRENCH).getName());
    verify(navigationService, times(2)).updateNode(eq(2L), states.capture());
    assertEquals("#{portal.classic.home}", states.getValue().getLabel());
    assertNull(states.getValue().getIcon());

    update = new NavigationItemUpdate();
    update.setLabel("Start");
    update.setLabels(Map.of("en", "Begin"));
    navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER);
    verify(descriptionService, times(3)).setDescriptions(eq("2"), descriptions.capture());
    assertEquals("Start", descriptions.getValue().get(Locale.ENGLISH).getName());
    assertEquals("Accueil", descriptions.getValue().get(Locale.FRENCH).getName());
    verify(navigationService, times(3)).updateNode(eq(2L), states.capture());
    assertEquals("Start", states.getValue().getLabel());
  }

  @Test
  public void updateNodeAndPagePermissionsMergesTheVisibility() throws Exception {
    long future = System.currentTimeMillis() + 3_600_000L;
    NodeState stored = new NodeState.Builder().label("Team").visibility(Visibility.TEMPORAL).startPublicationTime(1000L).endPublicationTime(2000L).build();
    NodeData node = storedNode(2L, stored);
    ArgumentCaptor<NodeState> states = ArgumentCaptor.forClass(NodeState.class);

    NavigationItemUpdate update = new NavigationItemUpdate();
    update.setIcon("fa-users");
    navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER);
    verify(navigationService).updateNode(eq(2L), states.capture());
    assertEquals(Visibility.TEMPORAL, states.getValue().getVisibility());
    assertEquals(1000L, states.getValue().getStartPublicationTime());
    assertEquals(2000L, states.getValue().getEndPublicationTime());

    update = new NavigationItemUpdate();
    update.setVisible(true);
    navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER);
    verify(navigationService, times(2)).updateNode(eq(2L), states.capture());
    assertEquals(Visibility.TEMPORAL, states.getValue().getVisibility());

    update = new NavigationItemUpdate();
    update.setVisible(false);
    navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER);
    verify(navigationService, times(3)).updateNode(eq(2L), states.capture());
    assertEquals(Visibility.HIDDEN, states.getValue().getVisibility());
    assertEquals(-1L, states.getValue().getStartPublicationTime());

    update = new NavigationItemUpdate();
    update.setSchedule(new NodeSchedule(null, null));
    navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER);
    verify(navigationService, times(4)).updateNode(eq(2L), states.capture());
    assertEquals(Visibility.DISPLAYED, states.getValue().getVisibility());
    assertEquals(-1L, states.getValue().getEndPublicationTime());

    update = new NavigationItemUpdate();
    update.setSchedule(new NodeSchedule(future, future + 1000L));
    navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER);
    verify(navigationService, times(5)).updateNode(eq(2L), states.capture());
    assertEquals(Visibility.TEMPORAL, states.getValue().getVisibility());
    assertEquals(future, states.getValue().getStartPublicationTime());
    assertEquals(future + 1000L, states.getValue().getEndPublicationTime());

    NavigationItemUpdate hiddenSchedule = new NavigationItemUpdate();
    hiddenSchedule.setVisible(false);
    hiddenSchedule.setSchedule(new NodeSchedule(future, future + 1000L));
    assertEquals(NavigationLayoutService.SCHEDULE_ON_HIDDEN_NODE,
                 assertThrows(IllegalArgumentException.class,
                              () -> navigationLayoutService.updateNodeAndPagePermissions(2L, hiddenSchedule, TEST_USER)).getMessage());
    NavigationItemUpdate pastSchedule = new NavigationItemUpdate();
    pastSchedule.setSchedule(new NodeSchedule(1000L, future));
    assertEquals(NavigationLayoutService.SCHEDULE_START_PAST,
                 assertThrows(IllegalArgumentException.class,
                              () -> navigationLayoutService.updateNodeAndPagePermissions(2L, pastSchedule, TEST_USER)).getMessage());
    NavigationItemUpdate reversedSchedule = new NavigationItemUpdate();
    reversedSchedule.setSchedule(new NodeSchedule(future + 1000L, future));
    assertEquals(NavigationLayoutService.SCHEDULE_END_BEFORE_START,
                 assertThrows(IllegalArgumentException.class,
                              () -> navigationLayoutService.updateNodeAndPagePermissions(2L, reversedSchedule, TEST_USER)).getMessage());
    NavigationItemUpdate halfSchedule = new NavigationItemUpdate();
    halfSchedule.setSchedule(new NodeSchedule(null, future));
    assertEquals(NavigationLayoutService.SCHEDULE_INCOMPLETE,
                 assertThrows(IllegalArgumentException.class,
                              () -> navigationLayoutService.updateNodeAndPagePermissions(2L, halfSchedule, TEST_USER)).getMessage());
    verify(navigationService, times(5)).updateNode(eq(2L), any());

    storedNode(4L, new NodeState.Builder().label("Docs").visibility(Visibility.HIDDEN).build());
    update = new NavigationItemUpdate();
    update.setSchedule(new NodeSchedule(null, null));
    navigationLayoutService.updateNodeAndPagePermissions(4L, update, TEST_USER);
    verify(navigationService).updateNode(eq(4L), states.capture());
    assertEquals(Visibility.HIDDEN, states.getValue().getVisibility());
    update = new NavigationItemUpdate();
    update.setVisible(true);
    navigationLayoutService.updateNodeAndPagePermissions(4L, update, TEST_USER);
    verify(navigationService, times(2)).updateNode(eq(4L), states.capture());
    assertEquals(Visibility.DISPLAYED, states.getValue().getVisibility());
    storedNode(5L, new NodeState.Builder().label("Admin").visibility(Visibility.SYSTEM).build());
    update = new NavigationItemUpdate();
    update.setSchedule(new NodeSchedule(null, null));
    navigationLayoutService.updateNodeAndPagePermissions(5L, update, TEST_USER);
    verify(navigationService).updateNode(eq(5L), states.capture());
    assertEquals(Visibility.SYSTEM, states.getValue().getVisibility());
    assertNotNull(node);
  }

  @Test
  public void updateNodeAndPagePermissionsWritesThePageStepsFirstAndPutsThemBackOnFailure() throws Exception {
    NodeState stored = new NodeState.Builder().label("Site").pageRef(PAGE_KEY).visibility(Visibility.DISPLAYED).build();
    storedNode(2L, stored);
    PageState previous = new PageState("Site", null, false, false, false, null, null, List.of("Everyone"), "*:/platform/users", "LINK", "https://old.example");
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(new PageContext(PAGE_KEY, previous));
    Map<Locale, State> storedLabels = Map.of(Locale.ENGLISH, new State("Site", null));
    when(descriptionService.getDescriptions("2")).thenReturn(storedLabels);
    ArgumentCaptor<PermissionUpdateModel> permissions = ArgumentCaptor.forClass(PermissionUpdateModel.class);

    NavigationItemUpdate update = new NavigationItemUpdate();
    update.setLink("https://meeds.io");
    update.setLabels(Map.of("fr", "Site web"));
    update.setAccessPermissions(List.of("*:/platform/administrators"));
    navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER);
    InOrder order = inOrder(pageLayoutService, navigationService);
    order.verify(pageLayoutService).updatePageLink(PAGE_KEY, "https://meeds.io", TEST_USER);
    order.verify(pageLayoutService).updatePagePermissions(eq(PAGE_KEY), permissions.capture(), eq(TEST_USER));
    order.verify(navigationService).updateNode(eq(2L), any());
    assertEquals(List.of("*:/platform/administrators"), permissions.getValue().getAccessPermissions());
    assertEquals("*:/platform/users", permissions.getValue().getEditPermission());

    doThrow(new IllegalStateException("storage")).when(navigationService).updateNode(eq(2L), any());
    assertThrows(IllegalStateException.class, () -> navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER));
    verify(pageLayoutService, times(2)).updatePageLink(PAGE_KEY, "https://meeds.io", TEST_USER);
    verify(pageLayoutService).updatePageLink(PAGE_KEY, "https://old.example", TEST_USER);
    verify(pageLayoutService, times(3)).updatePagePermissions(eq(PAGE_KEY), permissions.capture(), eq(TEST_USER));
    assertEquals(List.of("Everyone"), permissions.getValue().getAccessPermissions());
    assertEquals("*:/platform/users", permissions.getValue().getEditPermission());
    verify(layoutService, never()).remove(any(PageKey.class));
    InOrder labels = inOrder(descriptionService);
    labels.verify(descriptionService).setDescriptions(eq("2"), argThat(m -> m.containsKey(Locale.FRENCH)));
    labels.verify(descriptionService).setDescriptions("2", storedLabels);
  }

  @Test
  public void updateNodeAndPagePermissionsPutsTheLinkBackWhenThePermissionsFailAfterIt() throws Exception {
    NodeState stored = new NodeState.Builder().label("Site").pageRef(PAGE_KEY).visibility(Visibility.DISPLAYED).build();
    storedNode(2L, stored);
    PageState previous = new PageState("Site", null, false, false, false, null, null, List.of("Everyone"), "*:/platform/users", "LINK", "https://old.example");
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(new PageContext(PAGE_KEY, previous));
    doThrow(new IllegalStateException("storage")).when(pageLayoutService).updatePagePermissions(eq(PAGE_KEY), any(), eq(TEST_USER));

    NavigationItemUpdate update = new NavigationItemUpdate();
    update.setLink("https://meeds.io");
    update.setAccessPermissions(List.of("*:/platform/administrators"));
    assertThrows(IllegalStateException.class, () -> navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER));

    InOrder order = inOrder(pageLayoutService);
    order.verify(pageLayoutService).updatePageLink(PAGE_KEY, "https://meeds.io", TEST_USER);
    order.verify(pageLayoutService).updatePagePermissions(eq(PAGE_KEY), any(), eq(TEST_USER));
    order.verify(pageLayoutService).updatePageLink(PAGE_KEY, "https://old.example", TEST_USER);
    verify(pageLayoutService, times(1)).updatePagePermissions(eq(PAGE_KEY), any(), eq(TEST_USER));
    verify(navigationService, never()).updateNode(anyLong(), any());
    verify(descriptionService, never()).setDescriptions(any(), any());
    verify(layoutService, never()).remove(any(PageKey.class));
  }

  @Test
  public void updateNodeAndPagePermissionsCreatesThePageAndRemovesItOnFailure() throws Exception {
    NodeState stored = new NodeState.Builder().label("Team").visibility(Visibility.DISPLAYED).build();
    storedNode(2L, stored);
    PageKey createdKey = PageKey.parse("portal::test::team_2");
    PageCreateModel pageModel = new PageCreateModel();
    pageModel.setPageName("team");
    when(pageContext.getKey()).thenReturn(createdKey);
    when(pageLayoutService.createPage(pageModel, TEST_USER)).thenReturn(pageContext);
    NodeContext<NodeContext<Object>> root = newNodeContext();
    lenient().when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    ArgumentCaptor<NodeState> states = ArgumentCaptor.forClass(NodeState.class);

    NavigationItemUpdate update = new NavigationItemUpdate();
    update.setNewPage(pageModel);
    update.setAccessPermissions(List.of("Everyone"));
    update.setEditPermission("*:/platform/users");
    navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER);
    assertEquals(SITE_KEY.getTypeName(), pageModel.getPageSiteType());
    assertEquals(SITE_KEY.getName(), pageModel.getPageSiteName());
    assertEquals("*:/platform/users", pageModel.getEditPermission());
    assertEquals("Everyone", pageModel.getAccessPermissions()[0]);
    verify(pageLayoutService, never()).updatePagePermissions(any(), any(), any());
    verify(navigationService).updateNode(eq(2L), states.capture());
    assertEquals(createdKey, states.getValue().getPageRef());
    verify(listenerService).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, createdKey.format());

    doThrow(new IllegalStateException("storage")).when(navigationService).updateNode(eq(2L), any());
    assertThrows(IllegalStateException.class, () -> navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER));
    verify(layoutService).remove(createdKey);
  }

  @Test
  public void updateNodeAndPagePermissionsRePointsOrDetachesAndBroadcasts() throws Exception {
    PageKey newKey = PageKey.parse("portal::test::new");
    NodeState stored = new NodeState.Builder().label("Team").pageRef(PAGE_KEY).visibility(Visibility.DISPLAYED).build();
    storedNode(2L, stored);
    when(layoutService.getPageContext(newKey)).thenReturn(pageContext);
    when(pageContext.getKey()).thenReturn(newKey);
    when(aclService.canViewPage(newKey, TEST_USER)).thenReturn(true);
    NodeContext<NodeContext<Object>> root = newNodeContext();
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    when(root.getState()).thenReturn(null);
    when(root.getNodeCount()).thenReturn(0);
    Page abandonedPage = mock(Page.class);
    when(layoutService.getPage(PAGE_KEY)).thenReturn(abandonedPage);
    ArgumentCaptor<NodeState> states = ArgumentCaptor.forClass(NodeState.class);

    NavigationItemUpdate update = new NavigationItemUpdate();
    update.setPageRef(newKey.format());
    update.setTarget("NEW_TAB");
    navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER);
    verify(navigationService).updateNode(eq(2L), states.capture());
    assertEquals(newKey, states.getValue().getPageRef());
    assertEquals("NEW_TAB", states.getValue().getTarget());
    verify(listenerService).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, newKey.format());
    verify(listenerService).broadcast(NavigationLayoutService.PAGE_UNREACHABLE_EVENT, navigationLayoutService, abandonedPage);

    update = new NavigationItemUpdate();
    update.setDetachPage(true);
    navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER);
    verify(navigationService, times(2)).updateNode(eq(2L), states.capture());
    assertNull(states.getValue().getPageRef());
    verify(listenerService, times(2)).broadcast(NavigationLayoutService.PAGE_UNREACHABLE_EVENT, navigationLayoutService, abandonedPage);

    NavigationItemUpdate missing = new NavigationItemUpdate();
    missing.setPageRef("portal::test::missing");
    assertThrows(ObjectNotFoundException.class, () -> navigationLayoutService.updateNodeAndPagePermissions(2L, missing, TEST_USER));
  }

  /**
   * The name rule of createNodeWithPage leaves createNode and createDraftNode
   * as they are: the platform's own draft name carries the marker and the
   * username, a dot included
   */
  @Test
  public void createDraftNodeStaysOutsideTheNameRule() throws Exception {
    String dottedUser = "john.doe";
    when(nodeData.getParentId()).thenReturn("3");
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getName()).thenReturn("home");
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(localeConfigService.getDefaultLocaleConfig()).thenReturn(defaultLocaleConfig);
    when(defaultLocaleConfig.getLocale()).thenReturn(Locale.ENGLISH);
    when(navigationService.getNodeById(2L)).thenReturn(nodeData);
    when(aclService.canViewNavigation(SITE_KEY, PAGE_KEY, dottedUser)).thenReturn(true);
    PageKey clonedPageKey = PageKey.parse("portal::test::home_draft_john.doe");
    when(pageLayoutService.clonePage(PAGE_KEY, dottedUser, dottedUser)).thenReturn(clonedPageKey);
    when(navigationService.getNodeById(3L)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(aclService.canEditNavigation(SITE_KEY, dottedUser)).thenReturn(true);
    when(layoutService.getPageContext(argThat(k -> k.format().equals(clonedPageKey.format())))).thenReturn(pageContext);
    when(pageContext.getKey()).thenReturn(clonedPageKey);
    NodeData clonedNodeData = mock(NodeData.class);
    when(clonedNodeData.getId()).thenReturn("36");
    when(navigationService.getNodeById(36L)).thenReturn(clonedNodeData);
    when(navigationService.createNode(any(), any(), any(), any())).thenReturn(new NodeData[] { parentNodeData, clonedNodeData });

    navigationLayoutService.createDraftNode(2L, dottedUser);
    verify(navigationService).createNode(eq(3L), isNull(), eq("home_draft_john.doe"), any());
    // the draft page is the platform's own clone for this user, never a page
    // the caller chose: the view right on it is not asked
    verify(aclService, never()).canViewPage(any(), any());
  }

  /**
   * A draft node made for another user carries that user's name, as its page
   * does, and asks the caller's rights alone
   */
  @Test
  public void createDraftNodeForAnotherUserNamesItForThemAndChecksTheCaller() throws Exception {
    String owner = "bob";
    when(nodeData.getParentId()).thenReturn("3");
    when(nodeData.getState()).thenReturn(nodeState);
    when(nodeData.getSiteKey()).thenReturn(SITE_KEY);
    when(nodeData.getName()).thenReturn("home");
    when(nodeState.getPageRef()).thenReturn(PAGE_KEY);
    when(localeConfigService.getDefaultLocaleConfig()).thenReturn(defaultLocaleConfig);
    when(defaultLocaleConfig.getLocale()).thenReturn(Locale.ENGLISH);
    when(navigationService.getNodeById(2L)).thenReturn(nodeData);
    lenient().when(aclService.canViewNavigation(SITE_KEY, PAGE_KEY, owner)).thenReturn(true);
    lenient().when(aclService.canEditNavigation(SITE_KEY, owner)).thenReturn(true);
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.createDraftNode(2L, owner, TEST_USER));

    when(aclService.canViewNavigation(SITE_KEY, PAGE_KEY, TEST_USER)).thenReturn(true);
    PageKey clonedPageKey = PageKey.parse("portal::test::home_draft_bob");
    when(pageLayoutService.clonePage(PAGE_KEY, owner, TEST_USER)).thenReturn(clonedPageKey);
    when(navigationService.getNodeById(3L)).thenReturn(parentNodeData);
    when(parentNodeData.getSiteKey()).thenReturn(SITE_KEY);
    assertThrows(IllegalAccessException.class, () -> navigationLayoutService.createDraftNode(2L, owner, TEST_USER));
    verify(navigationService, never()).createNode(any(), any(), any(), any());

    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    when(layoutService.getPageContext(argThat(k -> k.format().equals(clonedPageKey.format())))).thenReturn(pageContext);
    when(pageContext.getKey()).thenReturn(clonedPageKey);
    NodeData clonedNodeData = mock(NodeData.class);
    when(clonedNodeData.getId()).thenReturn("36");
    when(navigationService.getNodeById(36L)).thenReturn(clonedNodeData);
    when(navigationService.createNode(any(), any(), any(), any())).thenReturn(new NodeData[] { parentNodeData, clonedNodeData });

    assertEquals(clonedNodeData, navigationLayoutService.createDraftNode(2L, owner, TEST_USER));
    ArgumentCaptor<NodeState> state = ArgumentCaptor.forClass(NodeState.class);
    verify(navigationService).createNode(eq(3L), isNull(), eq("home_draft_bob"), state.capture());
    assertEquals(clonedPageKey, state.getValue().getPageRef());
    verify(pageLayoutService, never()).clonePage(any(), eq(TEST_USER), eq(TEST_USER));
  }

  /**
   * An existing page, whose view right the test user holds or not
   */
  private PageContext existingPage(PageKey key, boolean viewable) {
    PageContext context = mock(PageContext.class);
    lenient().when(context.getKey()).thenReturn(key);
    lenient().when(layoutService.getPageContext(key)).thenReturn(context);
    lenient().when(aclService.canViewPage(key, TEST_USER)).thenReturn(viewable);
    return context;
  }

  /**
   * The drawer sends no labels when the user left the name untouched: the
   * node keeps its bundle key and gets no stored label, whatever resolved
   * label it sends, while the icon color it changes is saved
   */
  @Test
  public void updateNodeKeepsABundleLabelWhenOnlyTheIconColorChanges() throws Exception {
    storedNode(2L, new NodeState.Builder().label("#{portal.classic.home}").icon("fa-home").pageRef(PAGE_KEY).build());
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    when(pageContext.getKey()).thenReturn(PAGE_KEY);
    ArgumentCaptor<NodeState> states = ArgumentCaptor.forClass(NodeState.class);

    NavigationUpdateModel model = new NavigationUpdateModel();
    model.setNodeLabel("Home");
    model.setIcon("fa-home");
    model.setPageRef(PAGE_KEY.format());
    model.setVisible(true);
    model.setIconColor("#1A2B3C");
    navigationLayoutService.updateNode(2L, model, TEST_USER);

    verify(navigationService).updateNode(eq(2L), states.capture());
    assertEquals("#{portal.classic.home}", states.getValue().getLabel());
    assertEquals("#1A2B3C", states.getValue().getIconColor());
    verify(descriptionService, never()).setDescriptions(any(), any());

    model.setIconColor(null);
    navigationLayoutService.updateNode(2L, model, TEST_USER);
    verify(navigationService, times(2)).updateNode(eq(2L), states.capture());
    assertNull(states.getValue().getIconColor());
  }

  /**
   * A description added to a node with stored translations keeps them, and a
   * stored icon color is kept when the update states none
   */
  @Test
  public void updateNodeAddsADescriptionAndKeepsTheTranslations() throws Exception {
    storedNode(2L, new NodeState.Builder().label("Home").iconColor("#ABC").build());
    when(descriptionService.getDescriptions("2")).thenReturn(new HashMap<>(Map.of(Locale.ENGLISH,
                                                                                  new State("Home", null),
                                                                                  Locale.FRENCH,
                                                                                  new State("Accueil", null))));
    ArgumentCaptor<NodeState> states = ArgumentCaptor.forClass(NodeState.class);
    @SuppressWarnings("unchecked")
    ArgumentCaptor<Map<Locale, State>> translations = ArgumentCaptor.forClass(Map.class);

    NavigationUpdateModel model = new NavigationUpdateModel();
    model.setNodeLabel("Accueil");
    model.setVisible(true);
    model.setDescriptions(Map.of("en", "Teams and projects"));
    navigationLayoutService.updateNode(2L, model, TEST_USER);

    verify(descriptionService).setDescriptions(eq("2"), translations.capture());
    assertState("Home", "Teams and projects", translations.getValue().get(Locale.ENGLISH));
    assertState("Accueil", null, translations.getValue().get(Locale.FRENCH));
    verify(navigationService).updateNode(eq(2L), states.capture());
    assertEquals("Home", states.getValue().getLabel());
    assertEquals("#ABC", states.getValue().getIconColor());

    model.setDescriptions(Map.of("en", " "));
    model.setLabels(Map.of("fr", "Maison"));
    navigationLayoutService.updateNode(2L, model, TEST_USER);
    verify(descriptionService, times(2)).setDescriptions(eq("2"), translations.capture());
    assertState("Home", null, translations.getValue().get(Locale.ENGLISH));
    assertState("Maison", null, translations.getValue().get(Locale.FRENCH));
    verify(navigationService, times(2)).updateNode(eq(2L), states.capture());
    assertEquals("Accueil", states.getValue().getLabel());
  }

  /**
   * The navigation tool's path keeps the descriptions of every language on a
   * visibility change, and its icon color is merged over the stored one
   */
  @Test
  public void updateNodeAndPagePermissionsKeepsTheDescriptions() throws Exception {
    lenient().when(localeConfigService.getDefaultLocaleConfig()).thenReturn(defaultLocaleConfig);
    lenient().when(defaultLocaleConfig.getLocale()).thenReturn(Locale.ENGLISH);
    storedNode(2L, new NodeState.Builder().label("Home").iconColor("#ABCDEF").build());
    when(descriptionService.getDescriptions("2")).thenReturn(new HashMap<>(Map.of(Locale.ENGLISH,
                                                                                  new State("Home", "Our teams"),
                                                                                  Locale.FRENCH,
                                                                                  new State("Accueil", "Nos équipes"))));
    ArgumentCaptor<NodeState> states = ArgumentCaptor.forClass(NodeState.class);
    @SuppressWarnings("unchecked")
    ArgumentCaptor<Map<Locale, State>> translations = ArgumentCaptor.forClass(Map.class);

    NavigationItemUpdate update = new NavigationItemUpdate();
    update.setVisible(false);
    navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER);
    verify(descriptionService).setDescriptions(eq("2"), translations.capture());
    assertState("Home", "Our teams", translations.getValue().get(Locale.ENGLISH));
    assertState("Accueil", "Nos équipes", translations.getValue().get(Locale.FRENCH));
    verify(navigationService).updateNode(eq(2L), states.capture());
    assertEquals(Visibility.HIDDEN, states.getValue().getVisibility());
    assertEquals("#ABCDEF", states.getValue().getIconColor());

    update = new NavigationItemUpdate();
    update.setIconColor("");
    update.setDescriptions(Map.of("fr", "Toutes les équipes"));
    navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER);
    verify(descriptionService, times(2)).setDescriptions(eq("2"), translations.capture());
    assertState("Home", "Our teams", translations.getValue().get(Locale.ENGLISH));
    assertState("Accueil", "Toutes les équipes", translations.getValue().get(Locale.FRENCH));
    verify(navigationService, times(2)).updateNode(eq(2L), states.capture());
    assertNull(states.getValue().getIconColor());
  }

  @Test
  public void iconColorAndDescriptionAreChecked() throws Exception {
    storedNode(2L, new NodeState.Builder().label("Home").build());
    for (String color : List.of("#12345", "#1234567", "red", "#GGG", "javascript:alert(1)")) {
      NavigationUpdateModel model = new NavigationUpdateModel();
      model.setLabels(Map.of("en", "Home"));
      model.setIconColor(color);
      IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                                                () -> navigationLayoutService.updateNode(2L, model, TEST_USER));
      assertEquals(NavigationLayoutService.ICON_COLOR_NOT_ACCEPTED, e.getMessage(), color);
    }
    NavigationItemUpdate update = new NavigationItemUpdate();
    update.setDescriptions(Map.of("en", "x".repeat(NavigationLayoutService.MAX_DESCRIPTION_LENGTH + 1)));
    IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                                              () -> navigationLayoutService.updateNodeAndPagePermissions(2L, update, TEST_USER));
    assertEquals(NavigationLayoutService.DESCRIPTION_TOO_LONG, e.getMessage());
    verify(navigationService, never()).updateNode(anyLong(), any());
    verify(descriptionService, never()).setDescriptions(any(), any());

    for (String color : List.of("#abc", "#ABCD", "#a1b2c3", "#A1B2C3D4")) {
      NavigationUpdateModel model = new NavigationUpdateModel();
      model.setLabels(Map.of("en", "Home"));
      model.setIconColor(color);
      navigationLayoutService.updateNode(2L, model, TEST_USER);
    }
    verify(navigationService, times(4)).updateNode(eq(2L), any());
  }

  private void assertState(String name, String description, State state) {
    assertNotNull(state);
    assertEquals(name, state.getName());
    assertEquals(description, state.getDescription());
  }

  private NodeData storedNode(long id, NodeState state) {
    NodeData node = mock(NodeData.class);
    lenient().when(node.getId()).thenReturn(String.valueOf(id));
    lenient().when(node.getSiteKey()).thenReturn(SITE_KEY);
    lenient().when(node.getState()).thenReturn(state);
    when(navigationService.getNodeById(id)).thenReturn(node);
    lenient().when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    return node;
  }

  /**
   * The site's navigation: a root holding the parent node 3, whose children
   * are the given list, read at every load
   */
  private void parentWithChildren(List<NodeContext<NodeContext<Object>>> children) {
    NodeContext<NodeContext<Object>> root = newNodeContext();
    NodeContext<NodeContext<Object>> parent = newNodeContext();
    lenient().when(root.getId()).thenReturn("1");
    lenient().when(root.getNodeCount()).thenReturn(1);
    lenient().when(root.get(0)).thenReturn(parent);
    lenient().when(parent.getId()).thenReturn("3");
    lenient().when(parent.getNodeCount()).thenAnswer(i -> children.size());
    lenient().when(parent.get(anyInt())).thenAnswer(i -> children.get(i.getArgument(0)));
    lenient().when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
  }

  @Test
  public void defaultParentIsTheFirstDisplayedOrScheduledItemOfTheRoot() {
    assertNull(navigationLayoutService.getDefaultParentNodeId(SITE_KEY));

    NodeContext<NodeContext<Object>> root = rootWithChildren(Visibility.HIDDEN,
                                                              Visibility.DRAFT,
                                                              Visibility.SYSTEM,
                                                              Visibility.DISPLAYED,
                                                              Visibility.TEMPORAL);
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    assertEquals(34L, navigationLayoutService.getDefaultParentNodeId(SITE_KEY));

    root = rootWithChildren(Visibility.HIDDEN, Visibility.TEMPORAL, Visibility.DISPLAYED);
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    assertEquals(32L, navigationLayoutService.getDefaultParentNodeId(SITE_KEY));

    root = rootWithChildren(Visibility.HIDDEN, Visibility.DRAFT, Visibility.SYSTEM);
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    assertEquals(30L, navigationLayoutService.getDefaultParentNodeId(SITE_KEY));

    root = rootWithChildren();
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    assertEquals(30L, navigationLayoutService.getDefaultParentNodeId(SITE_KEY));
  }

  @Test
  public void defaultParentIsAFirstItemTheMenuKeepsForItsChildrenOrItsUnsetVisibility() {
    NodeContext<NodeContext<Object>> root = childContext("30", "default");
    NodeContext<NodeContext<Object>> hiddenWithItems = itemContext(31, Visibility.HIDDEN, -1, -1);
    lenient().when(hiddenWithItems.getNodeCount()).thenReturn(2);
    NodeContext<NodeContext<Object>> displayed = itemContext(32, Visibility.DISPLAYED, -1, -1);
    lenient().when(root.getNodeCount()).thenReturn(2);
    lenient().when(root.get(0)).thenReturn(hiddenWithItems);
    lenient().when(root.get(1)).thenReturn(displayed);
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    assertEquals(31L, navigationLayoutService.getDefaultParentNodeId(SITE_KEY));

    NodeContext<NodeContext<Object>> unset = itemContext(33, null, -1, -1);
    lenient().when(root.get(0)).thenReturn(unset);
    assertEquals(33L, navigationLayoutService.getDefaultParentNodeId(SITE_KEY));
  }

  @Test
  public void defaultParentSkipsAScheduledItemOutsideItsWindow() {
    long hour = 3600000L;
    long now = System.currentTimeMillis();
    long[] notStarted = { now + hour, -1 };
    long[] ended = { -1, now - hour };
    long[] current = { now - hour, now + hour };

    NodeContext<NodeContext<Object>> root = rootWithScheduledChildren(notStarted, ended, current);
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    assertEquals(33L, navigationLayoutService.getDefaultParentNodeId(SITE_KEY));

    root = rootWithScheduledChildren(notStarted, ended);
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    assertEquals(30L, navigationLayoutService.getDefaultParentNodeId(SITE_KEY));
  }

  /**
   * A navigation root of id 30 whose children, of ids 31, 32…, have the given
   * visibilities in that order, a scheduled one with no start and no end
   */
  private NodeContext<NodeContext<Object>> rootWithChildren(Visibility... visibilities) {
    NodeContext<NodeContext<Object>> root = childContext("30", "default");
    lenient().when(root.getNodeCount()).thenReturn(visibilities.length);
    for (int i = 0; i < visibilities.length; i++) {
      NodeContext<NodeContext<Object>> child = itemContext(31 + i, visibilities[i], -1, -1);
      lenient().when(root.get(i)).thenReturn(child);
    }
    return root;
  }

  /**
   * A navigation root of id 30 whose children, of ids 31, 32…, are scheduled
   * with the given start and end times, -1 for none
   */
  private NodeContext<NodeContext<Object>> rootWithScheduledChildren(long[]... windows) {
    NodeContext<NodeContext<Object>> root = childContext("30", "default");
    lenient().when(root.getNodeCount()).thenReturn(windows.length);
    for (int i = 0; i < windows.length; i++) {
      NodeContext<NodeContext<Object>> child = itemContext(31 + i, Visibility.TEMPORAL, windows[i][0], windows[i][1]);
      lenient().when(root.get(i)).thenReturn(child);
    }
    return root;
  }

  private NodeContext<NodeContext<Object>> itemContext(int id, Visibility visibility, long start, long end) {
    NodeContext<NodeContext<Object>> child = childContext(String.valueOf(id), "item" + id);
    NodeState state = mock(NodeState.class);
    lenient().when(state.getVisibility()).thenReturn(visibility);
    lenient().when(state.getStartPublicationTime()).thenReturn(start);
    lenient().when(state.getEndPublicationTime()).thenReturn(end);
    lenient().when(child.getState()).thenReturn(state);
    return child;
  }

  private NodeContext<NodeContext<Object>> childContext(String id, String name) {
    NodeContext<NodeContext<Object>> child = newNodeContext();
    lenient().when(child.getId()).thenReturn(id);
    lenient().when(child.getName()).thenReturn(name);
    lenient().when(child.getNodeCount()).thenReturn(0);
    return child;
  }
}
