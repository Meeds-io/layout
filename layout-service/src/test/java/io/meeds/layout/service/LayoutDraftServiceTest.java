/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2026 Meeds Association contact@meeds.io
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.Visibility;
import org.exoplatform.portal.mop.navigation.NodeContext;
import org.exoplatform.portal.mop.navigation.NodeData;
import org.exoplatform.portal.mop.navigation.NodeState;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.mop.service.NavigationService;

import io.meeds.social.coediting.model.CoeditionObjectDraft;
import io.meeds.social.coediting.model.CoeditionObjectKey;
import io.meeds.social.coediting.service.CoeditingService;

@SpringBootTest(classes = { LayoutDraftService.class })
@ExtendWith(MockitoExtension.class)
public class LayoutDraftServiceTest {

  private static final String  USER        = "john";

  private static final long    LIVE_NODE   = 11L;

  private static final long    DRAFT_NODE  = 12L;

  private static final long    SITE_ID     = 5L;

  private static final PageKey LIVE_PAGE   = PageKey.parse("portal::test::home");

  private static final PageKey DRAFT_PAGE  = PageKey.parse("portal::test::home_draft_john");

  private static final String  OWNER       = "bob";

  private static final String  CALLER      = "root";

  private static final SiteKey SITE        = SiteKey.portal("test");

  private static final PageKey OWNER_DRAFT = PageKey.parse("portal::test::home_draft_bob");

  @MockitoBean
  private CoeditingService     coeditingService;

  @MockitoBean
  private NavigationService    navigationService;

  @MockitoBean
  private LayoutService        layoutService;

  @MockitoBean
  private SiteLayoutService    siteLayoutService;

  @MockitoBean
  private NavigationLayoutService navigationLayoutService;

  @MockitoBean
  private PageLayoutService    pageLayoutService;

  @MockitoBean
  private LayoutAclService     aclService;

  @Autowired
  private LayoutDraftService   layoutDraftService;

  @Test
  public void draftPageIsTheOneTheRevisionNames() {
    revision(LayoutDraftService.NAVIGATION_OBJECT_TYPE, String.valueOf(LIVE_NODE), String.valueOf(DRAFT_NODE));
    NodeData liveNode = node("home", LIVE_PAGE);
    NodeData draftNode = node("home_draft_john", DRAFT_PAGE);
    when(navigationService.getNodeById(LIVE_NODE)).thenReturn(liveNode);
    when(navigationService.getNodeById(DRAFT_NODE)).thenReturn(draftNode);
    when(layoutService.getPage(DRAFT_PAGE)).thenReturn(new Page());

    assertEquals(DRAFT_PAGE, layoutDraftService.getDraftPageKey(LIVE_NODE, USER));
  }

  @Test
  public void revisionNamingANodeThatIsNotThisUsersDraftOfThisPageReadsAsNoDraft() {
    revision(LayoutDraftService.NAVIGATION_OBJECT_TYPE, String.valueOf(LIVE_NODE), String.valueOf(DRAFT_NODE));
    NodeData liveNode = node("home", LIVE_PAGE);
    when(navigationService.getNodeById(LIVE_NODE)).thenReturn(liveNode);

    NodeData otherUsersDraft = node("home_draft_bob", PageKey.parse("portal::test::home_draft_bob"));
    when(navigationService.getNodeById(DRAFT_NODE)).thenReturn(otherUsersDraft);
    assertNull(layoutDraftService.getDraftPageKey(LIVE_NODE, USER));

    NodeData liveNodeOfAnotherPage = node("other", PageKey.parse("portal::test::other"));
    when(navigationService.getNodeById(DRAFT_NODE)).thenReturn(liveNodeOfAnotherPage);
    assertNull(layoutDraftService.getDraftPageKey(LIVE_NODE, USER));

    verify(layoutService, never()).getPage(any(PageKey.class));
  }

  @Test
  public void leftoverDraftWithoutRevisionIsNeverRead() {
    when(coeditingService.getRevision(any(), any())).thenReturn(null);

    assertNull(layoutDraftService.getDraftPageKey(LIVE_NODE, USER));
    verify(navigationService, never()).getNodeById(anyLong());
    verify(layoutService, never()).getPage(any(PageKey.class));
  }

  @Test
  public void revisionNamingAVanishedDraftReadsAsNoDraft() {
    revision(LayoutDraftService.NAVIGATION_OBJECT_TYPE, String.valueOf(LIVE_NODE), String.valueOf(DRAFT_NODE));
    NodeData liveNode = node("home", LIVE_PAGE);
    NodeData draftNode = node("home_draft_john", DRAFT_PAGE);
    when(navigationService.getNodeById(LIVE_NODE)).thenReturn(liveNode);
    when(navigationService.getNodeById(DRAFT_NODE)).thenReturn(draftNode);
    when(layoutService.getPage(DRAFT_PAGE)).thenReturn(null);

    assertNull(layoutDraftService.getDraftPageKey(LIVE_NODE, USER));
  }

  @Test
  public void nonNumericRevisionReadsAsNoDraft() {
    revision(LayoutDraftService.NAVIGATION_OBJECT_TYPE, String.valueOf(LIVE_NODE), "abc");

    assertNull(layoutDraftService.getDraftPageKey(LIVE_NODE, USER));
    verify(navigationService, never()).getNodeById(anyLong());
  }

  @Test
  public void draftSiteIsThisUsersDraftOfThisSite() {
    revision(LayoutDraftService.SITE_OBJECT_TYPE, String.valueOf(SITE_ID), "77");
    when(layoutService.getPortalConfig(SITE_ID)).thenReturn(new PortalConfig("portal", "test"));
    PortalConfig draftSite = new PortalConfig(PortalConfig.DRAFT, "portal_test_draft_john");
    when(layoutService.getPortalConfig(77L)).thenReturn(draftSite);

    assertEquals(draftSite.getSiteKey(), layoutDraftService.getDraftSiteKey(SITE_ID, USER));
  }

  @Test
  public void revisionNamingALiveSiteOrAnotherUsersDraftReadsAsNoDraft() {
    revision(LayoutDraftService.SITE_OBJECT_TYPE, String.valueOf(SITE_ID), "77");
    when(layoutService.getPortalConfig(SITE_ID)).thenReturn(new PortalConfig("portal", "test"));

    when(layoutService.getPortalConfig(77L)).thenReturn(new PortalConfig("portal", "test"));
    assertNull(layoutDraftService.getDraftSiteKey(SITE_ID, USER));

    when(layoutService.getPortalConfig(77L)).thenReturn(new PortalConfig(PortalConfig.DRAFT, "portal_test_draft_bob"));
    assertNull(layoutDraftService.getDraftSiteKey(SITE_ID, USER));

    when(layoutService.getPortalConfig(77L)).thenReturn(new PortalConfig(PortalConfig.DRAFT, "portal_other_draft_john"));
    assertNull(layoutDraftService.getDraftSiteKey(SITE_ID, USER));
  }

  @Test
  public void aDraftSiteNamesTheSiteItWasMadeFrom() {
    PortalConfig draftSite = new PortalConfig(PortalConfig.DRAFT, "portal_test_draft_john");
    draftSite.setProperty(SiteLayoutService.DRAFT_OF_PROPERTY, String.valueOf(SITE_ID));
    when(layoutService.getPortalConfig(SITE_ID)).thenReturn(new PortalConfig("portal", "test"));

    assertEquals(SiteKey.portal("test"), layoutDraftService.getLiveSiteKey(draftSite, USER));
  }

  @Test
  public void aDraftSitePropertyNamingAnotherSiteOrAnotherUsersDraftNamesNoSite() {
    when(layoutService.getPortalConfig(SITE_ID)).thenReturn(new PortalConfig("portal", "test"));
    when(layoutService.getPortalConfig(78L)).thenReturn(new PortalConfig("portal", "other"));

    PortalConfig forged = new PortalConfig(PortalConfig.DRAFT, "portal_test_draft_john");
    forged.setProperty(SiteLayoutService.DRAFT_OF_PROPERTY, "78");
    assertNull(layoutDraftService.getLiveSiteKey(forged, USER));

    PortalConfig othersDraft = new PortalConfig(PortalConfig.DRAFT, "portal_test_draft_bob");
    othersDraft.setProperty(SiteLayoutService.DRAFT_OF_PROPERTY, String.valueOf(SITE_ID));
    assertNull(layoutDraftService.getLiveSiteKey(othersDraft, USER));

    PortalConfig liveSite = new PortalConfig("portal", "portal_test_draft_john");
    liveSite.setProperty(SiteLayoutService.DRAFT_OF_PROPERTY, String.valueOf(SITE_ID));
    assertNull(layoutDraftService.getLiveSiteKey(liveSite, USER));

    PortalConfig unknown = new PortalConfig(PortalConfig.DRAFT, "portal_test_draft_john");
    unknown.setProperty(SiteLayoutService.DRAFT_OF_PROPERTY, "404");
    assertNull(layoutDraftService.getLiveSiteKey(unknown, USER));

    PortalConfig invalid = new PortalConfig(PortalConfig.DRAFT, "portal_test_draft_john");
    invalid.setProperty(SiteLayoutService.DRAFT_OF_PROPERTY, "portal_test");
    assertNull(layoutDraftService.getLiveSiteKey(invalid, USER));

    assertNull(layoutDraftService.getLiveSiteKey(new PortalConfig(PortalConfig.DRAFT, "portal_test_draft_john"), USER));
    assertNull(layoutDraftService.getLiveSiteKey(null, USER));
  }

  @Test
  public void draftNamesFollowTheEditors() {
    assertEquals("home_draft_john", layoutDraftService.draftNodeName("home", USER));
    assertEquals(PageKey.parse("portal::test::home_draft_john"), LayoutDraftService.draftPageKey(LIVE_PAGE, USER));
    assertEquals(LIVE_PAGE, LayoutDraftService.livePageKey(PageKey.parse("portal::test::home_draft_john"), "john"));
    assertEquals(LIVE_PAGE, LayoutDraftService.livePageKey(LIVE_PAGE, "john"));
    for (String notADraftOfTheUser : List.of("home_draft_mary", "home_draft_john_5f1c", "home_draft_2027", "_draft_john")) {
      PageKey pageKey = PageKey.parse("portal::test::" + notADraftOfTheUser);
      assertEquals(pageKey, LayoutDraftService.livePageKey(pageKey, "john"));
    }
    PageKey draftPageKey = PageKey.parse("portal::test::home_draft_john");
    assertEquals(draftPageKey, LayoutDraftService.livePageKey(draftPageKey, null));
    assertEquals("group_/spaces/x_draft_john", LayoutDraftService.draftSiteName(new PortalConfig("group", "/spaces/x"), USER));
  }

  @Test
  public void liveNodeIsTheFirstNonDraftNodeReferencingThePage() {
    NodeContext<NodeContext<Object>> root = context("default", null, 0L);
    NodeContext<NodeContext<Object>> draft = context("home_draft_john", LIVE_PAGE, DRAFT_NODE);
    NodeContext<NodeContext<Object>> other = context("other", PageKey.parse("portal::test::other"), 13L);
    NodeContext<NodeContext<Object>> live = context("home", LIVE_PAGE, LIVE_NODE);
    children(root, draft, other);
    children(other, live);
    when(navigationService.loadNode(SiteKey.portal("test"))).thenReturn(root);
    when(coeditingService.getRevision(any(), any())).thenReturn(null);

    assertEquals(LIVE_NODE, layoutDraftService.findLiveNodeId(LIVE_PAGE, USER));
  }

  /**
   * A page shown by two items: the item whose revision names the user's
   * draft wins, so a draft built in the editor from either item is the one
   * the tools resume rather than re-cloned away
   */
  @Test
  public void liveNodeIsTheOneWhoseRevisionNamesTheUsersDraftWhenThePageHasSeveral() {
    long secondNode = 14L;
    NodeContext<NodeContext<Object>> root = context("default", null, 0L);
    NodeContext<NodeContext<Object>> first = context("home", LIVE_PAGE, LIVE_NODE);
    NodeContext<NodeContext<Object>> second = context("home-again", LIVE_PAGE, secondNode);
    children(root, first, second);
    when(navigationService.loadNode(SiteKey.portal("test"))).thenReturn(root);
    when(coeditingService.getRevision(any(), any())).thenReturn(null);
    revision(LayoutDraftService.NAVIGATION_OBJECT_TYPE, String.valueOf(secondNode), String.valueOf(DRAFT_NODE));
    NodeData secondLive = node("home-again", LIVE_PAGE);
    NodeData draftNode = node("home-again_draft_john", DRAFT_PAGE);
    when(navigationService.getNodeById(secondNode)).thenReturn(secondLive);
    when(navigationService.getNodeById(DRAFT_NODE)).thenReturn(draftNode);
    when(layoutService.getPage(DRAFT_PAGE)).thenReturn(new Page());

    assertEquals(secondNode, layoutDraftService.findLiveNodeId(LIVE_PAGE, USER));
  }

  @Test
  public void pageNoNodeReferencesHasNoLiveNode() {
    NodeContext<NodeContext<Object>> root = context("default", null, 0L);
    children(root, context("other", PageKey.parse("portal::test::other"), 13L));
    when(navigationService.loadNode(SiteKey.portal("test"))).thenReturn(root);

    assertNull(layoutDraftService.findLiveNodeId(LIVE_PAGE, USER));
  }

  @Test
  public void createDraftPageRecordsTheDraftNodeIdAsTheUsersRevision() throws Exception {
    NodeData draftNode = node("home_draft_john", DRAFT_PAGE);
    when(draftNode.getId()).thenReturn(String.valueOf(DRAFT_NODE));
    when(navigationLayoutService.createDraftNode(LIVE_NODE, USER)).thenReturn(draftNode);

    assertEquals(DRAFT_PAGE, layoutDraftService.createDraftPage(LIVE_NODE, USER));

    verify(coeditingService).setRevision(USER, navigationKey(), String.valueOf(DRAFT_NODE));
  }

  /**
   * The draft node's page reference is the user's to re-point through the
   * navigation: a node of the right name pointing at any other page reads
   * as no draft, so nothing of that page is published or answered
   */
  @Test
  public void draftNodeRepointedAtAnotherPageReadsAsNoDraft() throws Exception {
    PageKey otherPage = PageKey.parse("portal::other::secret");
    revision(LayoutDraftService.NAVIGATION_OBJECT_TYPE, String.valueOf(LIVE_NODE), String.valueOf(DRAFT_NODE));
    NodeData liveNode = node("home", LIVE_PAGE);
    NodeData repointed = node("home_draft_john", otherPage);
    when(navigationService.getNodeById(LIVE_NODE)).thenReturn(liveNode);
    when(navigationService.getNodeById(DRAFT_NODE)).thenReturn(repointed);
    lenient().when(layoutService.getPage(otherPage)).thenReturn(new Page());

    assertNull(layoutDraftService.getDraftPageKey(LIVE_NODE, USER));
    assertThrows(ObjectNotFoundException.class, () -> layoutDraftService.publishPage(LIVE_PAGE, LIVE_NODE, USER));
    assertThrows(ObjectNotFoundException.class, () -> layoutDraftService.discardDraftPage(LIVE_PAGE, LIVE_NODE, USER));
    verify(pageLayoutService, never()).getPageLayout(any(PageKey.class));
    verify(pageLayoutService, never()).updatePageLayout(any(), any(), anyBoolean(), any());
    verify(navigationLayoutService, never()).createDraftNode(anyLong(), any());
    verify(coeditingService, never()).removeRevision(any(), any());
  }

  @Test
  public void publishPageRefusesADraftTheUserMayNotEdit() throws Exception {
    ownDraftPage();
    when(aclService.canEditPage(DRAFT_PAGE, USER)).thenReturn(false);

    assertThrows(IllegalAccessException.class, () -> layoutDraftService.publishPage(LIVE_PAGE, LIVE_NODE, USER));

    verify(pageLayoutService, never()).getPageLayout(any(PageKey.class));
    verify(pageLayoutService, never()).updatePageLayout(any(), any(), anyBoolean(), any());
    verify(coeditingService, never()).removeRevision(any(), any());
  }

  @Test
  public void publishPageWritesTheRevisionsDraftOverTheLivePageAndRemovesTheRevision() throws Exception {
    ownDraftPage();
    when(aclService.canEditPage(DRAFT_PAGE, USER)).thenReturn(true);
    Page draftPage = new Page("draft");
    when(pageLayoutService.getPageLayout(DRAFT_PAGE)).thenReturn(draftPage);

    layoutDraftService.publishPage(LIVE_PAGE, LIVE_NODE, USER);

    InOrder order = inOrder(pageLayoutService, coeditingService);
    order.verify(pageLayoutService).updatePageLayout(LIVE_PAGE.format(), draftPage, true, USER);
    order.verify(coeditingService).removeRevision(USER, navigationKey());
    verify(navigationLayoutService, never()).createDraftNode(anyLong(), any());
  }

  @Test
  public void publishPageFailingOnTheLiveWriteKeepsTheRevision() throws Exception {
    ownDraftPage();
    when(aclService.canEditPage(DRAFT_PAGE, USER)).thenReturn(true);
    Page draftPage = new Page("draft");
    when(pageLayoutService.getPageLayout(DRAFT_PAGE)).thenReturn(draftPage);
    doThrow(new IllegalStateException("storage")).when(pageLayoutService).updatePageLayout(LIVE_PAGE.format(), draftPage, true, USER);

    assertThrows(IllegalStateException.class, () -> layoutDraftService.publishPage(LIVE_PAGE, LIVE_NODE, USER));

    verify(coeditingService, never()).removeRevision(any(), any());
  }

  /**
   * A leftover draft page without a revision, or a revision naming another
   * user's draft, reads as no draft: nothing is published or re-cloned
   */
  @Test
  public void publishAndDiscardPageWithoutADraftOfTheUserWriteNothing() throws Exception {
    when(coeditingService.getRevision(any(), any())).thenReturn(null);
    when(layoutService.getPage(DRAFT_PAGE)).thenReturn(new Page());
    assertThrows(ObjectNotFoundException.class, () -> layoutDraftService.publishPage(LIVE_PAGE, LIVE_NODE, USER));
    assertThrows(ObjectNotFoundException.class, () -> layoutDraftService.discardDraftPage(LIVE_PAGE, LIVE_NODE, USER));

    revision(LayoutDraftService.NAVIGATION_OBJECT_TYPE, String.valueOf(LIVE_NODE), String.valueOf(DRAFT_NODE));
    NodeData liveNode = node("home", LIVE_PAGE);
    NodeData otherUsersDraft = node("home_draft_bob", DRAFT_PAGE);
    when(navigationService.getNodeById(LIVE_NODE)).thenReturn(liveNode);
    when(navigationService.getNodeById(DRAFT_NODE)).thenReturn(otherUsersDraft);
    assertThrows(ObjectNotFoundException.class, () -> layoutDraftService.publishPage(LIVE_PAGE, LIVE_NODE, USER));
    assertThrows(ObjectNotFoundException.class, () -> layoutDraftService.discardDraftPage(LIVE_PAGE, LIVE_NODE, USER));

    verify(pageLayoutService, never()).updatePageLayout(any(), any(), anyBoolean(), any());
    verify(navigationLayoutService, never()).createDraftNode(anyLong(), any());
    verify(coeditingService, never()).removeRevision(any(), any());
    verify(coeditingService, never()).setRevision(any(), any(), any());
  }

  @Test
  public void discardDraftPageReclonesTheLivePageAndRecordsTheNewDraft() throws Exception {
    ownDraftPage();
    NodeData recloned = node("home_draft_john", DRAFT_PAGE);
    when(recloned.getId()).thenReturn(String.valueOf(DRAFT_NODE));
    when(navigationLayoutService.createDraftNode(LIVE_NODE, USER)).thenReturn(recloned);

    assertEquals(DRAFT_PAGE, layoutDraftService.discardDraftPage(LIVE_PAGE, LIVE_NODE, USER));

    verify(navigationLayoutService).createDraftNode(LIVE_NODE, USER);
    verify(coeditingService).setRevision(USER, navigationKey(), String.valueOf(DRAFT_NODE));
    verify(pageLayoutService, never()).updatePageLayout(any(), any(), anyBoolean(), any());
  }

  @Test
  public void createDraftSiteRecordsTheDraftIdAsTheUsersRevision() throws Exception {
    PortalConfig liveSite = new PortalConfig("portal", "test", "portal_" + SITE_ID);
    SiteKey draftKey = SiteKey.draft("portal_test_draft_john");
    when(siteLayoutService.createDraftSite(SiteKey.portal("test"), USER)).thenReturn(draftKey);
    when(layoutService.getPortalConfig(draftKey)).thenReturn(new PortalConfig(PortalConfig.DRAFT, "portal_test_draft_john", "draft_9"));

    assertEquals(draftKey, layoutDraftService.createDraftSite(liveSite, USER));
    verify(coeditingService).setRevision(USER, new CoeditionObjectKey(LayoutDraftService.SITE_OBJECT_TYPE, String.valueOf(SITE_ID)), "9");
  }

  @Test
  public void publishSiteWritesTheRevisionsDraftOverTheLiveSiteAndRemovesTheRevision() throws Exception {
    PortalConfig liveSite = new PortalConfig("portal", "test", "portal_" + SITE_ID);
    PortalConfig draftSite = draftSite("portal_test_draft_john");
    when(siteLayoutService.getSite(draftSite.getSiteKey(), USER)).thenReturn(draftSite);

    layoutDraftService.publishSite(liveSite, USER);

    InOrder order = inOrder(siteLayoutService, coeditingService);
    order.verify(siteLayoutService).updateSiteLayout(SiteKey.portal("test"), draftSite, true, USER);
    order.verify(coeditingService).removeRevision(USER, new CoeditionObjectKey(LayoutDraftService.SITE_OBJECT_TYPE, String.valueOf(SITE_ID)));
  }

  @Test
  public void publishSiteFailingOnTheLiveWriteKeepsTheRevision() throws Exception {
    PortalConfig liveSite = new PortalConfig("portal", "test", "portal_" + SITE_ID);
    PortalConfig draftSite = draftSite("portal_test_draft_john");
    when(siteLayoutService.getSite(draftSite.getSiteKey(), USER)).thenReturn(draftSite);
    doThrow(new IllegalStateException("storage")).when(siteLayoutService).updateSiteLayout(SiteKey.portal("test"), draftSite, true, USER);

    assertThrows(IllegalStateException.class, () -> layoutDraftService.publishSite(liveSite, USER));

    verify(coeditingService, never()).removeRevision(any(), any());
  }

  @Test
  public void publishAndDiscardWithoutADraftOfTheUserWriteNothing() throws Exception {
    PortalConfig liveSite = new PortalConfig("portal", "test", "portal_" + SITE_ID);
    when(coeditingService.getRevision(any(), any())).thenReturn(null);
    assertThrows(ObjectNotFoundException.class, () -> layoutDraftService.publishSite(liveSite, USER));
    assertThrows(ObjectNotFoundException.class, () -> layoutDraftService.discardDraftSite(liveSite, USER));

    draftSite("portal_test_draft_bob");
    assertThrows(ObjectNotFoundException.class, () -> layoutDraftService.publishSite(liveSite, USER));
    assertThrows(ObjectNotFoundException.class, () -> layoutDraftService.discardDraftSite(liveSite, USER));

    PortalConfig ownDraft = draftSite("portal_test_draft_john");
    when(siteLayoutService.getSite(ownDraft.getSiteKey(), USER)).thenThrow(new IllegalAccessException("owner only"));
    assertThrows(IllegalAccessException.class, () -> layoutDraftService.publishSite(liveSite, USER));

    verify(siteLayoutService, never()).updateSiteLayout(any(), any(), anyBoolean(), any());
    verify(siteLayoutService, never()).createDraftSite(any(), any());
    verify(coeditingService, never()).removeRevision(any(), any());
    verify(coeditingService, never()).setRevision(any(), any(), any());
  }

  @Test
  public void discardDraftSiteReclonesTheLiveSiteAndRecordsTheNewDraft() throws Exception {
    PortalConfig liveSite = new PortalConfig("portal", "test", "portal_" + SITE_ID);
    draftSite("portal_test_draft_john");
    SiteKey newDraftKey = SiteKey.draft("portal_test_draft_john");
    when(siteLayoutService.createDraftSite(SiteKey.portal("test"), USER)).thenReturn(newDraftKey);
    when(layoutService.getPortalConfig(newDraftKey)).thenReturn(new PortalConfig(PortalConfig.DRAFT, "portal_test_draft_john", "draft_10"));

    assertEquals(newDraftKey, layoutDraftService.discardDraftSite(liveSite, USER));

    verify(siteLayoutService).createDraftSite(SiteKey.portal("test"), USER);
    verify(coeditingService).setRevision(USER, new CoeditionObjectKey(LayoutDraftService.SITE_OBJECT_TYPE, String.valueOf(SITE_ID)), "10");
  }

  /**
   * The user's revision on the live site names draft site 9, stored with the
   * given name
   */
  private PortalConfig draftSite(String name) {
    revision(LayoutDraftService.SITE_OBJECT_TYPE, String.valueOf(SITE_ID), "9");
    PortalConfig liveSite = new PortalConfig("portal", "test", "portal_" + SITE_ID);
    PortalConfig draftSite = new PortalConfig(PortalConfig.DRAFT, name, "draft_9");
    when(layoutService.getPortalConfig(SITE_ID)).thenReturn(liveSite);
    when(layoutService.getPortalConfig(9L)).thenReturn(draftSite);
    return draftSite;
  }

  /**
   * The draft is the owner's by its names and its revision, and the caller's
   * by the rights checked: the owner's own rights are never asked
   */
  @Test
  public void draftMadeForAUserIsNamedAndRecordedForThemUnderTheCallersRights() throws Exception {
    liveNodeWithPage();
    callerRights(true, true);
    NodeContext<NodeContext<Object>> root = context("default", null, 0L);
    when(navigationService.loadNode(SITE)).thenReturn(root);
    NodeData draftNode = node("home_draft_bob", OWNER_DRAFT);
    when(draftNode.getId()).thenReturn("14");
    when(navigationLayoutService.createDraftNode(LIVE_NODE, OWNER, CALLER)).thenReturn(draftNode);

    assertSame(draftNode, layoutDraftService.createDraftPageFor(LIVE_NODE, OWNER, CALLER));

    verify(coeditingService).setRevision(OWNER, navigationKey(), "14");
    verify(coeditingService, never()).setRevision(eq(CALLER), any(), any());
    verify(aclService, never()).canEditPage(any(), eq(OWNER));
    verify(aclService, never()).canEditNavigation(any(), eq(OWNER));
    verify(navigationLayoutService, never()).deleteNode(anyLong());
    verify(layoutService, never()).remove(any(PageKey.class));
    verify(coeditingService, never()).removeRevision(any(), any());
  }

  /**
   * Each right of the caller is needed, the owner's own changing nothing,
   * and a refusal comes before any write
   */
  @Test
  public void draftForAUserIsRefusedToACallerLackingEitherRightBeforeAnyWrite() throws Exception {
    assertThrows(ObjectNotFoundException.class, () -> layoutDraftService.createDraftPageFor(LIVE_NODE, OWNER, CALLER));

    NodeData liveNode = node("home", LIVE_PAGE);
    lenient().when(liveNode.getSiteKey()).thenReturn(SITE);
    when(navigationService.getNodeById(LIVE_NODE)).thenReturn(liveNode);
    assertThrows(ObjectNotFoundException.class, () -> layoutDraftService.createDraftPageFor(LIVE_NODE, OWNER, CALLER));

    when(layoutService.getPage(LIVE_PAGE)).thenReturn(new Page());
    lenient().when(aclService.canEditPage(LIVE_PAGE, OWNER)).thenReturn(true);
    lenient().when(aclService.canEditNavigation(SITE, OWNER)).thenReturn(true);
    callerRights(false, true);
    assertThrows(IllegalAccessException.class, () -> layoutDraftService.createDraftPageFor(LIVE_NODE, OWNER, CALLER));
    callerRights(true, false);
    assertThrows(IllegalAccessException.class, () -> layoutDraftService.createDraftPageFor(LIVE_NODE, OWNER, CALLER));

    verifyNoDraftWrite();
    verify(navigationLayoutService, never()).createDraftNode(anyLong(), any(), any());
    verify(coeditingService, never()).setRevision(any(), any(), any());
  }

  /**
   * A fresh draft each time: the draft the owner already holds goes first,
   * its revision, then its node, then its page, before the new one is made
   */
  @Test
  public void draftForAUserDeletesTheOneTheyHoldBeforeMakingTheNewOne() throws Exception {
    liveNodeWithPage();
    callerRights(true, true);
    NodeContext<NodeContext<Object>> root = context("default", null, 0L);
    children(root, context("home", LIVE_PAGE, LIVE_NODE), draftContext("home_draft_bob", OWNER_DRAFT, DRAFT_NODE));
    when(navigationService.loadNode(SITE)).thenReturn(root);
    ownerRevision(String.valueOf(DRAFT_NODE));
    when(layoutService.getPage(OWNER_DRAFT)).thenReturn(new Page());
    NodeData newDraftNode = node("home_draft_bob", OWNER_DRAFT);
    when(newDraftNode.getId()).thenReturn("14");
    when(navigationLayoutService.createDraftNode(LIVE_NODE, OWNER, CALLER)).thenReturn(newDraftNode);

    assertSame(newDraftNode, layoutDraftService.createDraftPageFor(LIVE_NODE, OWNER, CALLER));

    InOrder order = inOrder(coeditingService, navigationLayoutService, layoutService);
    order.verify(coeditingService).removeRevision(OWNER, navigationKey());
    order.verify(navigationLayoutService).deleteNode(DRAFT_NODE);
    order.verify(layoutService).remove(OWNER_DRAFT);
    order.verify(navigationLayoutService).createDraftNode(LIVE_NODE, OWNER, CALLER);
    order.verify(coeditingService).setRevision(OWNER, navigationKey(), "14");
  }

  /**
   * The draft deleted is the one the platform's names designate, the node
   * named for this user and this live node that points at the page named for
   * this user and this page: a node of that name the site's editors pointed
   * elsewhere, a regular node carrying the name, another user's draft, a
   * draft node of another name pointed at that page and a revision naming
   * another node are all left
   */
  @Test
  public void draftDeletedIsTheOneNamedForThatUserAndThatPageOnly() throws Exception {
    liveNode();
    when(aclService.canEditNavigation(SITE, CALLER)).thenReturn(true);
    PageKey otherPage = PageKey.parse("portal::test::other_draft_bob");
    PageKey otherUsersDraft = PageKey.parse("portal::test::home_draft_bobby");
    NodeContext<NodeContext<Object>> root = context("default", null, 0L);
    NodeContext<NodeContext<Object>> parent = context("home", LIVE_PAGE, LIVE_NODE);
    children(root,
             draftContext("home_draft_bob", otherPage, 21L),
             context("home_draft_bob", OWNER_DRAFT, 22L),
             draftContext("home_draft_bobby", otherUsersDraft, 23L),
             draftContext("news_draft_bob", OWNER_DRAFT, 25L),
             parent);
    children(parent, draftContext("home_draft_bob", OWNER_DRAFT, 24L));
    when(navigationService.loadNode(SITE)).thenReturn(root);
    ownerRevision("21");
    when(layoutService.getPage(OWNER_DRAFT)).thenReturn(new Page());

    layoutDraftService.deleteDraftPageOf(LIVE_PAGE, LIVE_NODE, OWNER, CALLER);

    verify(navigationLayoutService).deleteNode(24L);
    verify(navigationLayoutService, never()).deleteNode(21L);
    verify(navigationLayoutService, never()).deleteNode(22L);
    verify(navigationLayoutService, never()).deleteNode(23L);
    verify(navigationLayoutService, never()).deleteNode(25L);
    verify(layoutService).remove(OWNER_DRAFT);
    verify(layoutService, never()).remove(otherPage);
    verify(layoutService, never()).remove(otherUsersDraft);
    verify(coeditingService, never()).removeRevision(any(), any());
  }

  @Test
  public void draftDeletedTakesItsRevisionThenItsNodeThenItsPage() throws Exception {
    liveNodeWithPage();
    callerRights(true, true);
    NodeContext<NodeContext<Object>> root = context("default", null, 0L);
    children(root, draftContext("home_draft_bob", OWNER_DRAFT, DRAFT_NODE));
    when(navigationService.loadNode(SITE)).thenReturn(root);
    ownerRevision(String.valueOf(DRAFT_NODE));
    when(layoutService.getPage(OWNER_DRAFT)).thenReturn(new Page());

    layoutDraftService.deleteDraftPageOf(LIVE_PAGE, LIVE_NODE, OWNER, CALLER);

    InOrder order = inOrder(coeditingService, navigationLayoutService, layoutService);
    order.verify(coeditingService).removeRevision(OWNER, navigationKey());
    order.verify(navigationLayoutService).deleteNode(DRAFT_NODE);
    order.verify(layoutService).remove(OWNER_DRAFT);
    verify(coeditingService, never()).removeRevision(eq(CALLER), any());
  }

  /**
   * The navigation right is always needed, and the right to write the page
   * drafted while that page exists: a draft outlives the page it was made
   * from, and is then deleted on the navigation right alone
   */
  @Test
  public void draftDeletionIsRefusedToACallerLackingARightBeforeAnyWrite() throws Exception {
    assertThrows(ObjectNotFoundException.class,
                 () -> layoutDraftService.deleteDraftPageOf(LIVE_PAGE, LIVE_NODE, OWNER, CALLER));

    liveNodeWithPage();
    lenient().when(aclService.canEditPage(LIVE_PAGE, OWNER)).thenReturn(true);
    lenient().when(aclService.canEditNavigation(SITE, OWNER)).thenReturn(true);
    callerRights(true, false);
    assertThrows(IllegalAccessException.class,
                 () -> layoutDraftService.deleteDraftPageOf(LIVE_PAGE, LIVE_NODE, OWNER, CALLER));
    callerRights(false, true);
    assertThrows(IllegalAccessException.class,
                 () -> layoutDraftService.deleteDraftPageOf(LIVE_PAGE, LIVE_NODE, OWNER, CALLER));
    verifyNoDraftWrite();

    when(layoutService.getPage(LIVE_PAGE)).thenReturn(null);
    NodeContext<NodeContext<Object>> root = context("default", null, 0L);
    when(navigationService.loadNode(SITE)).thenReturn(root);
    layoutDraftService.deleteDraftPageOf(LIVE_PAGE, LIVE_NODE, OWNER, CALLER);
    verifyNoDraftWrite();
  }

  private NodeData liveNode() {
    NodeData liveNode = node("home", LIVE_PAGE);
    lenient().when(liveNode.getSiteKey()).thenReturn(SITE);
    when(navigationService.getNodeById(LIVE_NODE)).thenReturn(liveNode);
    return liveNode;
  }

  private void liveNodeWithPage() {
    liveNode();
    when(layoutService.getPage(LIVE_PAGE)).thenReturn(new Page());
  }

  private void callerRights(boolean canEditPage, boolean canEditNavigation) {
    lenient().when(aclService.canEditPage(LIVE_PAGE, CALLER)).thenReturn(canEditPage);
    lenient().when(aclService.canEditNavigation(SITE, CALLER)).thenReturn(canEditNavigation);
  }

  private void ownerRevision(String revision) {
    CoeditionObjectDraft draft = new CoeditionObjectDraft();
    draft.setRevision(revision);
    when(coeditingService.getRevision(OWNER, navigationKey())).thenReturn(draft);
  }

  private void verifyNoDraftWrite() {
    verify(navigationLayoutService, never()).deleteNode(anyLong());
    verify(layoutService, never()).remove(any(PageKey.class));
    verify(coeditingService, never()).removeRevision(any(), any());
  }

  @SuppressWarnings("unchecked")
  private NodeContext<NodeContext<Object>> draftContext(String name, PageKey pageRef, long id) {
    NodeContext<NodeContext<Object>> node = mock(NodeContext.class);
    lenient().when(node.getName()).thenReturn(name);
    lenient().when(node.getState()).thenReturn(new NodeState.Builder().pageRef(pageRef).visibility(Visibility.DRAFT).build());
    lenient().when(node.getId()).thenReturn(String.valueOf(id));
    return node;
  }

  @Test
  public void draftNodeIsRecognisedByItsMarker() {
    assertTrue(layoutDraftService.isDraftNode("home_draft_john"));
    assertFalse(layoutDraftService.isDraftNode("home"));
    assertFalse(layoutDraftService.isDraftNode(null));
  }

  private void ownDraftPage() {
    revision(LayoutDraftService.NAVIGATION_OBJECT_TYPE, String.valueOf(LIVE_NODE), String.valueOf(DRAFT_NODE));
    NodeData liveNode = node("home", LIVE_PAGE);
    NodeData draftNode = node("home_draft_john", DRAFT_PAGE);
    when(navigationService.getNodeById(LIVE_NODE)).thenReturn(liveNode);
    when(navigationService.getNodeById(DRAFT_NODE)).thenReturn(draftNode);
    when(layoutService.getPage(DRAFT_PAGE)).thenReturn(new Page());
  }

  private CoeditionObjectKey navigationKey() {
    return new CoeditionObjectKey(LayoutDraftService.NAVIGATION_OBJECT_TYPE, String.valueOf(LIVE_NODE));
  }

  private void revision(String type, String id, String revision) {
    CoeditionObjectDraft draft = new CoeditionObjectDraft();
    draft.setRevision(revision);
    when(coeditingService.getRevision(USER, new CoeditionObjectKey(type, id))).thenReturn(draft);
  }

  private NodeData node(String name, PageKey pageRef) {
    NodeData nodeData = mock(NodeData.class);
    lenient().when(nodeData.getName()).thenReturn(name);
    lenient().when(nodeData.getState()).thenReturn(new NodeState.Builder().pageRef(pageRef).build());
    return nodeData;
  }

  @SuppressWarnings("unchecked")
  private NodeContext<NodeContext<Object>> context(String name, PageKey pageRef, long id) {
    NodeContext<NodeContext<Object>> node = mock(NodeContext.class);
    lenient().when(node.getName()).thenReturn(name);
    lenient().when(node.getState()).thenReturn(new NodeState.Builder().pageRef(pageRef).build());
    lenient().when(node.getId()).thenReturn(String.valueOf(id));
    return node;
  }

  @SafeVarargs
  private void children(NodeContext<NodeContext<Object>> parent, NodeContext<NodeContext<Object>>... children) {
    lenient().when(parent.getNodeCount()).thenReturn(children.length);
    for (int i = 0; i < children.length; i++) {
      lenient().when(parent.get(i)).thenReturn(children[i]);
    }
  }
}
