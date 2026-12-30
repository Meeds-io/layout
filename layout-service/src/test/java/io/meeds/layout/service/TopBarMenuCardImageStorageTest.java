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
package io.meeds.layout.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.apache.commons.codec.binary.Base64;
import org.apache.commons.lang3.ArrayUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.PropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.component.test.ConfigurationUnit;
import org.exoplatform.component.test.ConfiguredBy;
import org.exoplatform.component.test.ContainerScope;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.config.model.TransientApplicationState;
import org.exoplatform.portal.config.serialize.model.SiteLayout;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.pom.spi.portlet.Portlet;
import org.exoplatform.services.security.Identity;
import org.exoplatform.social.attachment.AttachmentPlugin;
import org.exoplatform.social.attachment.AttachmentService;
import org.exoplatform.social.attachment.model.FileAttachmentResourceList;
import org.exoplatform.social.attachment.model.ObjectAttachmentDetail;
import org.exoplatform.social.attachment.model.FileAttachmentObject;
import org.exoplatform.social.core.mock.MockUploadService;
import org.exoplatform.upload.UploadResource;
import org.exoplatform.upload.UploadService;

import io.meeds.kernel.test.AbstractSpringTest;
import io.meeds.layout.constant.TopBarMenuPreferences;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.model.TopBarMenuCardImageFile;
import io.meeds.layout.util.JsonUtils;
import io.meeds.spring.AvailableIntegration;

/**
 * The images and the preferences of a top bar navigation, written through the
 * platform's attachments and layout storage in the database, not mocks: what a
 * save that fails part way leaves
 */
@SpringBootTest(classes = {
  TopBarMenuCardImageStorageTest.TestConfiguration.class,
  TopBarMenuPreferencesWriter.class,
  TopBarMenuCardImageService.class,
  LayoutImageService.class,
}, properties = "spring.liquibase.change-log=classpath:changelog/layout-rdbms.db.changelog-master.xml")
@PropertySource("classpath:application.properties")
@PropertySource("classpath:application-common.properties")
@ConfiguredBy({
  @ConfigurationUnit(scope = ContainerScope.ROOT, path = "conf/configuration.xml"),
  @ConfigurationUnit(scope = ContainerScope.ROOT, path = "conf/exo.social.component.core-local-root-configuration.xml"),
  @ConfigurationUnit(scope = ContainerScope.PORTAL, path = "conf/portal/configuration.xml"),
  @ConfigurationUnit(scope = ContainerScope.PORTAL, path = "conf/exo.social.component.core-local-configuration.xml"),
})
@Tag("container")
public class TopBarMenuCardImageStorageTest extends AbstractSpringTest { // NOSONAR

  private static final String         USER = "root";

  private static final byte[]         PNG  = { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13 };

  @Autowired
  private TopBarMenuPreferencesWriter writer;

  @Autowired
  private TopBarMenuCardImageService  cardImageService;

  @Autowired
  private AttachmentService           attachmentService;

  @Autowired
  private UploadService               uploadService;

  @MockitoBean
  private SiteLayoutService           siteLayoutService;

  private LayoutService               layoutService;

  private PortalConfig                site;

  private Application                 window;

  public TopBarMenuCardImageStorageTest() {
    AbstractSpringTest.setTestClass(TopBarMenuCardImageStorageTest.class);
  }

  @BeforeEach
  public void setUp() throws Exception {
    begin();
    layoutService = getContainer().getComponentInstanceOfType(LayoutService.class);
    attachmentService.addPlugin(new SiteEditorsPlugin());
    site = createSite("mobile", "SCROLLING_TABS", TopBarMenuPreferences.MENU_NAME, "menu");
    window = (Application) site.getPortalLayout().getChildren().get(0);
    doAnswer(invocation -> {
      Portlet preferences = layoutService.load(window.getState());
      invocation.<List<PortletInstancePreference>> getArgument(2).forEach(p -> preferences.setValue(p.getName(), p.getValue()));
      layoutService.save(window.getState(), preferences);
      return null;
    }).when(siteLayoutService).updateSiteApplicationPreferences(any(), anyLong(), any(), any(), anyBoolean());
  }

  @AfterEach
  public void tearDown() {
    end();
  }

  @Test
  public void savesTheImagesAndThePreferencesTogether() throws Exception {
    save(Map.of("solutions", upload(true)));
    assertEquals("MENU_BUTTON", mobile());
    assertEquals(1, files(site, "solutions").size());
  }

  @Test
  public void keepsThePreferencesAndEveryImageWhenOneImageIsNotSaved() throws Exception {
    cardImageService.saveImages(site.getId(), "menu", Map.of("solutions", upload(true)), USER, () -> null);
    restartTransaction();
    List<String> before = files(site, "solutions");
    Map<String, String> images = new LinkedHashMap<>();
    images.put("solutions", upload(true));
    images.put("offers", upload(false));
    assertThrows(IllegalStateException.class, () -> save(images));
    restartTransaction();
    assertEquals("SCROLLING_TABS", mobile());
    assertEquals(before, files(site, "solutions"));
    assertEquals(List.of(), files(site, "offers"));
  }

  @Test
  public void keepsTheImageWhenThePreferencesAreNotSaved() throws Exception {
    cardImageService.saveImages(site.getId(), "menu", Map.of("solutions", upload(true)), USER, () -> null);
    restartTransaction();
    List<String> before = files(site, "solutions");
    doAnswer(invocation -> {
      throw new IllegalStateException("not saved");
    }).when(siteLayoutService).updateSiteApplicationPreferences(any(), anyLong(), any(), any(), anyBoolean());
    Map<String, String> images = Map.of("solutions", upload(true));
    assertThrows(IllegalStateException.class, () -> save(images));
    restartTransaction();
    assertEquals(before, files(site, "solutions"));
  }

  @Test
  public void aDraftHasImagesOfItsOwnUntilItIsPublished() throws Exception {
    PortalConfig draft = createSite();
    cardImageService.saveImages(site.getId(), "menu", Map.of("solutions", upload(true)), USER, () -> null);
    restartTransaction();
    List<String> live = files(site, "solutions");
    cardImageService.copySiteImages(site.getId(), draft.getId());
    restartTransaction();
    assertEquals(1, files(draft, "solutions").size());
    assertNotEquals(live, files(draft, "solutions"));

    cardImageService.saveImages(draft.getId(), "menu", Map.of("solutions", "", "offers", upload(true)), USER, () -> null);
    restartTransaction();
    assertEquals(live, files(site, "solutions"));
    assertEquals(List.of(), files(site, "offers"));

    cardImageService.publishImages(draft.getId(), site.getId(), Set.of("menu"));
    restartTransaction();
    assertEquals(List.of(), files(site, "solutions"));
    assertEquals(1, files(site, "offers").size());

    cardImageService.deleteSiteImages(draft.getId());
    restartTransaction();
    assertEquals(List.of(), files(draft, "offers"));
    assertEquals(1, files(site, "offers").size());
  }

  @Test
  public void aCardHoldingTwoImagesIsCopiedAndPublishedWithTheNewestOne() throws Exception {
    PortalConfig draft = createSite();
    cardImageService.saveImages(site.getId(), "menu", Map.of("solutions", upload(true)), USER, () -> null);
    String newest = addImage(site, "solutions");
    assertEquals(2, files(site, "solutions").size());

    cardImageService.copySiteImages(site.getId(), draft.getId());
    restartTransaction();
    assertEquals(List.of(newest), names(draft, "solutions"));

    newest = addImage(draft, "solutions");
    cardImageService.publishImages(draft.getId(), site.getId(), Set.of("menu"));
    restartTransaction();
    assertEquals(List.of(newest), names(site, "solutions"));
  }

  @Test
  public void anArchiveCarriesTheImagesToTheSiteMadeFromIt() throws Exception {
    PortalConfig imported = createSite();
    PortalConfig copy = createSite();
    cardImageService.saveImages(site.getId(), "menu", Map.of("solutions", upload(true), "offers", upload(true)), USER, () -> null);
    addImage(site, "solutions");
    cardImageService.copySiteImages(site.getId(), copy.getId());
    restartTransaction();

    List<TopBarMenuCardImageFile> archive = List.of(JsonUtils.fromJsonString(JsonUtils.toJsonString(cardImageService.exportSiteImages(site.getId())),
                                                                             TopBarMenuCardImageFile[].class));
    assertEquals(2, archive.size());
    cardImageService.importSiteImages(imported.getId(), archive, 1l);
    restartTransaction();

    // a copy holds the newest image of each card
    assertEquals(Set.copyOf(cardImageService.exportSiteImages(copy.getId())), Set.copyOf(archive));
    assertEquals(1, files(imported, "solutions").size());
    assertEquals(1, files(imported, "offers").size());
    assertEquals(Set.copyOf(archive), Set.copyOf(cardImageService.exportSiteImages(imported.getId())));
  }

  @Test
  public void anArchiveLeavesOutTheImagesTheDrawerWouldRefuse() throws Exception {
    String png = Base64.encodeBase64String(PNG);
    String tooLarge = Base64.encodeBase64String(new byte[(int) TopBarMenuCardImageService.MAX_IMAGE_SIZE + 1]);
    List<TopBarMenuCardImageFile> archive = new ArrayList<>();
    archive.add(null);
    archive.add(new TopBarMenuCardImageFile("menu", "svg", "image/svg+xml", png));
    archive.add(new TopBarMenuCardImageFile("menu", "noType", null, png));
    archive.add(new TopBarMenuCardImageFile("menu", "large", "image/png", tooLarge));
    archive.add(new TopBarMenuCardImageFile("menu", "empty", "image/png", " "));
    archive.add(new TopBarMenuCardImageFile("menu", "a/b", "image/png", png));
    archive.add(new TopBarMenuCardImageFile("menu", " ", "image/png", png));
    archive.add(new TopBarMenuCardImageFile("menu:x", "offers", "image/png", png));
    archive.add(new TopBarMenuCardImageFile("menu", "solutions", "image/png", png));
    archive.add(new TopBarMenuCardImageFile("menu", "solutions", "image/jpeg", png));

    cardImageService.importSiteImages(site.getId(), archive, 1l);
    cardImageService.importSiteImages(site.getId(), null, 1l);
    restartTransaction();

    assertEquals(List.of(new TopBarMenuCardImageFile("menu", "solutions", "image/png", png)),
                 cardImageService.exportSiteImages(site.getId()));
  }

  /**
   * Leaves a card with one image more, as a replaced image that could not be
   * deleted does
   *
   * @return the name of the added image, which its copies keep
   */
  private String addImage(PortalConfig portalConfig, String pageName) throws Exception {
    List<String> before = names(portalConfig, pageName);
    FileAttachmentResourceList list = new FileAttachmentResourceList();
    list.setObjectType(TopBarMenuCardImageService.OBJECT_TYPE);
    list.setObjectId(TopBarMenuCardImageService.objectId(portalConfig.getId(), "menu", pageName));
    list.setUploadedFiles(new ArrayList<>(List.of(new FileAttachmentObject(null, upload(true), null, null, null, null))));
    list.setAttachedFiles(files(portalConfig, pageName).stream()
                                                       .map(file -> new FileAttachmentObject(file, null, null, null, null, null))
                                                       .toList());
    list.setUserIdentityId(1l);
    attachmentService.saveAttachments(list, new Identity(USER));
    restartTransaction();
    List<String> added = new ArrayList<>(names(portalConfig, pageName));
    added.removeAll(before);
    assertEquals(1, added.size());
    return added.get(0);
  }

  private List<String> names(PortalConfig portalConfig, String pageName) {
    return attachmentService.getAttachments(TopBarMenuCardImageService.OBJECT_TYPE,
                                            TopBarMenuCardImageService.objectId(portalConfig.getId(), "menu", pageName))
                            .getAttachments()
                            .stream()
                            .map(ObjectAttachmentDetail::getName)
                            .toList();
  }

  private void save(Map<String, String> images) throws Exception {
    writer.write(site, window, List.of(new PortletInstancePreference("mobile", "MENU_BUTTON")), images, USER);
  }

  private String mobile() {
    return layoutService.load(window.getState()).getValue("mobile");
  }

  private List<String> files(PortalConfig portalConfig, String pageName) {
    return attachmentService.getAttachmentFileIds(TopBarMenuCardImageService.OBJECT_TYPE,
                                                  TopBarMenuCardImageService.objectId(portalConfig.getId(), "menu", pageName));
  }

  private PortalConfig createSite(String... preferences) {
    Portlet portlet = new Portlet();
    for (int i = 0; i < preferences.length; i += 2) {
      portlet.setValue(preferences[i], preferences[i + 1]);
    }
    Application application = new Application();
    application.setState(new TransientApplicationState("social/TopBarMenu", portlet));
    application.setAccessPermissions(new String[] { "Everyone" });
    SiteLayout layout = new SiteLayout();
    layout.setChildren(new ArrayList<>(List.of(application)));
    SiteKey siteKey = SiteKey.portal("cards" + UUID.randomUUID().toString().replace("-", ""));
    PortalConfig portalConfig = new PortalConfig(siteKey.getTypeName(), siteKey.getName());
    portalConfig.setAccessPermissions(new String[] { "Everyone" });
    portalConfig.setEditPermission("*:/platform/administrators");
    portalConfig.setPortalLayout(layout);
    layoutService.create(portalConfig);
    restartTransaction();
    return layoutService.getPortalConfig(siteKey);
  }

  private String upload(boolean readable) throws Exception {
    File file = File.createTempFile("card-image", ".png");
    // each image has a content of its own
    byte[] content = ArrayUtils.addAll(PNG, UUID.randomUUID().toString().getBytes());
    Files.write(file.toPath(), content);
    String uploadId = String.valueOf(Math.abs(UUID.randomUUID().getMostSignificantBits()));
    UploadResource resource = new UploadResource(uploadId,
                                                 file.getName(),
                                                 "image/png",
                                                 file.getPath(),
                                                 content.length,
                                                 content.length,
                                                 UploadResource.UPLOADED_STATUS);
    resource.setOwner(USER);
    ((MockUploadService) uploadService).getUploadResources().put(uploadId, resource);
    if (readable) {
      file.deleteOnExit();
    } else {
      Files.delete(file.toPath());
    }
    return uploadId;
  }

  @EnableAutoConfiguration
  @ComponentScan({ AvailableIntegration.KERNEL_TEST_MODULE, AvailableIntegration.JPA_MODULE, AvailableIntegration.LIQUIBASE_MODULE })
  static class TestConfiguration {
  }

  /** Stands for Social's plugin of the cards' images, which is not in this module */
  private static class SiteEditorsPlugin extends AttachmentPlugin {

    @Override
    public String getObjectType() {
      return TopBarMenuCardImageService.OBJECT_TYPE;
    }

    @Override
    public boolean hasAccessPermission(Identity userIdentity, String entityId) {
      return true;
    }

    @Override
    public boolean hasEditPermission(Identity userIdentity, String entityId) {
      return true;
    }

    @Override
    public long getAudienceId(String objectId) {
      return 0;
    }

    @Override
    public long getSpaceId(String objectId) {
      return 0;
    }

  }

}
