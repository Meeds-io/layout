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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.function.Executable;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.ModelStyle;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.config.model.PageBody;
import org.exoplatform.portal.config.model.PersistentApplicationState;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.config.model.TransientApplicationState;
import org.exoplatform.portal.mop.SiteFilter;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.SiteType;
import org.exoplatform.portal.mop.Visibility;
import org.exoplatform.portal.mop.navigation.NodeContext;
import org.exoplatform.portal.mop.navigation.NodeState;
import org.exoplatform.portal.mop.page.PageContext;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.page.PageState;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.mop.service.NavigationService;
import org.exoplatform.portal.pom.spi.portlet.Portlet;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import io.meeds.layout.constant.Alignment;
import io.meeds.layout.constant.BackgroundMode;
import io.meeds.layout.constant.DisplayMode;
import io.meeds.layout.constant.HeightPreset;
import io.meeds.layout.constant.LayoutVersion;
import io.meeds.layout.constant.NavigationItemType;
import io.meeds.layout.constant.SectionType;
import io.meeds.layout.model.ApplicationDescription;
import io.meeds.layout.model.BackgroundBlock;
import io.meeds.layout.model.BorderBlock;
import io.meeds.layout.model.CellDescription;
import io.meeds.layout.model.CornersBlock;
import io.meeds.layout.model.LayoutApplicationEntry;
import io.meeds.layout.model.MarginsBlock;
import io.meeds.layout.model.NavigationItemDescription;
import io.meeds.layout.model.PageDescription;
import io.meeds.layout.model.BackgroundImageBlock;
import io.meeds.layout.model.ElementStyling;
import io.meeds.layout.model.SectionDescription;
import io.meeds.layout.model.SidesBlock;
import io.meeds.layout.model.SiteColumnDescription;
import io.meeds.layout.model.SiteContainerDescription;
import io.meeds.layout.model.SiteContainerOptions;
import io.meeds.layout.model.SiteDescription;
import io.meeds.layout.model.SiteLayoutUpdate;
import io.meeds.layout.model.SiteSummary;
import io.meeds.layout.model.StylingDescription;
import io.meeds.layout.model.TextBlock;
import io.meeds.layout.model.TextRoleBlock;
import io.meeds.layout.model.ApplicationCode;
import io.meeds.layout.model.WidgetCodeDescription;
import io.meeds.layout.model.ApplicationSettingsContext;
import io.meeds.layout.model.ImageConsumption;
import io.meeds.layout.model.ImageTarget;
import io.meeds.layout.model.LayoutModel;
import io.meeds.layout.model.PortletInstanceContext;
import io.meeds.layout.model.NodeLabel;
import io.meeds.layout.model.PortletInstance;
import io.meeds.layout.model.PortletInstanceCategory;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.util.EntityMapper;

import lombok.SneakyThrows;

@SpringBootTest(classes = { LayoutDescriptionService.class, LayoutStylingService.class })
@ExtendWith(MockitoExtension.class)
public class LayoutDescriptionServiceTest {

  private static final String      USER       = "john";

  private static final String      PAGE_REF   = "portal::test::home";

  private static final String      WIDGET_CONTENT_ID = "ide/WidgetPortlet";

  private static final JsonMapper  JSON       = JsonMapper.builder().build();

  private static final SiteKey     SITE_KEY   = SiteKey.portal("test");

  private static final String      FLEX_CLASS =
                                              "d-flex flex-column d-md-grid layout-sticky-application grid-cols grid-cols-md-12 grid-cols-lg-12 grid-cols-xl-12";

  @MockitoBean
  private LayoutService            layoutService;

  @MockitoBean
  private PortletInstanceService   portletInstanceService;

  @MockitoBean
  private LayoutAclService         aclService;

  @MockitoBean
  private NavigationService        navigationService;

  @MockitoBean
  private NavigationLayoutService  navigationLayoutService;

  @MockitoBean
  private LayoutDraftService       layoutDraftService;

  @MockitoBean
  private ApplicationCodeService      applicationCodeService;

  @MockitoBean
  private ApplicationSettingsService applicationSettingsService;

  @Autowired
  private LayoutDescriptionService descriptionService;

  @BeforeEach
  public void setUp() {
    lenient().when(aclService.hasAccessPermission(any(), eq(USER))).thenReturn(true);
    lenient().when(layoutService.getId(any())).thenReturn("layout/Test");
    lenient().when(portletInstanceService.getApplicationPortletInstanceId(anyLong())).thenReturn(0L);
  }

  @Test
  public void hiddenElementsRefusalPointsToTheToolsThatWorkAroundThem() {
    assertEquals("not allowed: page holds elements you cannot see; adjust it with move_layout_application, set_layout_styles and set_layout_visibility",
                 PageLayoutAssembler.PAGE_LAYOUT_HIDDEN);
    assertEquals("not allowed: site layout holds elements you cannot see; adjust it with move_layout_application, set_layout_styles and set_layout_visibility",
                 SiteLayoutAssembler.SITE_LAYOUT_HIDDEN);
    assertEquals("not allowed: page holds elements you cannot see; keep cell_id 7; adjust it with move_layout_application, set_layout_styles and set_layout_visibility",
                 String.format(PageLayoutAssembler.KEEP_CELL_FORMAT, "7"));
    assertEquals("not allowed: page holds elements you cannot see; keep section_id 9 with 3 columns; adjust it with move_layout_application, set_layout_styles and set_layout_visibility",
                 String.format(PageLayoutAssembler.KEEP_SECTION_FORMAT, "9", 3));
  }

  @Test
  public void shippedFlexSectionReadsAsAThreeColumnDynamicSection() {
    Container section = shippedSection("flexSection");
    assertEquals(FLEX_CLASS, section.getCssClass().trim());
    assertEquals(3, section.getChildren().size());
    section.getChildren().forEach(cell -> {
      assertEquals(LayoutDescriptionService.CELL_TEMPLATE, ((Container) cell).getTemplate());
      assertEquals(4, descriptionService.breakpointValue(cell.getCssClass(), LayoutDescriptionService.CELL_COLSPAN_PREFIX));
      assertEquals(1, descriptionService.breakpointValue(cell.getCssClass(), LayoutDescriptionService.CELL_ROWSPAN_PREFIX));
    });

    PageDescription description = descriptionService.toPageDescription(page(section), PAGE_REF, LayoutVersion.PUBLISHED);

    assertNull(description.editorCompatible());
    assertEquals(LayoutVersion.PUBLISHED, description.version());
    assertEquals(1, description.sections().size());
    SectionDescription dynamic = description.sections().get(0);
    assertEquals(SectionType.DYNAMIC, dynamic.type());
    assertEquals(section.getStorageId(), dynamic.sectionId());
    assertEquals(3, dynamic.columns());
    assertEquals(3, dynamic.columnsContent().size());
    assertNull(dynamic.cells());
    assertEquals(DisplayMode.BOTH, dynamic.display());
    assertNotNull(dynamic.styling());
    assertFalse(dynamic.styling().margins().enabled());
    assertNull(dynamic.styling().border());
    assertNull(dynamic.styling().height());
  }

  @Test
  public void shippedGridSectionReadsAsATwelveByFiveGrid() {
    Container section = shippedSection("gridSection");

    PageDescription description = descriptionService.toPageDescription(page(section), PAGE_REF, LayoutVersion.DRAFT);

    SectionDescription grid = description.sections().get(0);
    assertEquals(SectionType.GRID, grid.type());
    assertEquals(12, grid.columns());
    assertEquals(5, grid.rows());
    assertNull(grid.columnsContent());
    assertNull(grid.display());
    assertEquals(60, grid.cells().size());
    CellDescription first = grid.cells().get(0);
    assertEquals(1, first.row());
    assertEquals(1, first.column());
    assertNull(first.rowSpan());
    assertNull(first.columnSpan());
    CellDescription last = grid.cells().get(59);
    assertEquals(5, last.row());
    assertEquals(12, last.column());
  }

  @Test
  public void gridCellApplicationHasNoHeightBlock() {
    Container section = container(LayoutDescriptionService.GRID_TEMPLATE,
                                  "d-flex flex-column d-md-grid grid-cols grid-cols-xl-1 grid-rows grid-rows-xl-1");
    Container cell = cell("grid-cell");
    Application application = application("42", null, null);
    application.setHeight("300px");
    children(cell, application);
    children(section, cell);

    ApplicationDescription description = descriptionService.toPageDescription(page(section), PAGE_REF, LayoutVersion.PUBLISHED)
                                                            .sections()
                                                            .get(0)
                                                            .cells()
                                                            .get(0)
                                                            .application();

    assertEquals("42", description.applicationId());
    assertNull(description.styling().height());
    assertNotNull(description.styling().border());
    assertEquals(DisplayMode.BOTH, description.display());
  }

  @Test
  public void pageLayoutWritesTheEditorsTokensForEachDynamicColumnCount() throws Exception {
    Container shippedCell = (Container) shippedSection("flexSection").getChildren().get(0);
    for (int columns : PageLayoutAssembler.DYNAMIC_COLUMNS) {
      SectionDescription section = new SectionDescription(null, SectionType.DYNAMIC, columns, null, null, null, null, null);
      LayoutModel result = toPageLayout(List.of(section), storedPage());
      LayoutModel parent = result.getChildren().get(0);
      assertEquals(EntityMapper.PAGE_LAYOUT_TEMPLATE, parent.getTemplate());
      LayoutModel written = parent.getChildren().get(0);
      assertEquals(LayoutDescriptionService.FLEX_TEMPLATE, written.getTemplate());
      assertEquals(FLEX_CLASS, written.getCssClass());
      assertEquals(columns, written.getChildren().size());
      written.getChildren().forEach(cell -> {
        assertEquals(LayoutDescriptionService.CELL_TEMPLATE, cell.getTemplate());
        assertTrue(cell.getCssClass().startsWith(PageLayoutAssembler.FLEX_CELL_TOKEN + " "), cell.getCssClass());
        assertEquals(12 / columns, descriptionService.breakpointValue(cell.getCssClass(), LayoutDescriptionService.CELL_COLSPAN_PREFIX));
        assertEquals(1, descriptionService.breakpointValue(cell.getCssClass(), LayoutDescriptionService.CELL_ROWSPAN_PREFIX));
      });
      if (columns == 3) {
        assertEquals(shippedCell.getCssClass().trim(), written.getChildren().get(0).getCssClass());
      }
      SectionDescription read = descriptionService.toPageDescription(result.toPage(), PAGE_REF, LayoutVersion.DRAFT).sections().get(0);
      assertEquals(SectionType.DYNAMIC, read.type());
      assertEquals(columns, read.columns());
      assertEquals(DisplayMode.BOTH, read.display());
    }
  }

  @Test
  public void pageLayoutWritesTheGridMatrixInReadingOrderAndReadsBackAtTheSamePositions() throws Exception {
    instance(10L, "content/NewsListView", "News");
    PortletInstance linksInstance = instance(11L, "layout/Links", "Links");
    when(portletInstanceService.getPortletInstances(0, USER, Locale.ENGLISH, true)).thenReturn(List.of(linksInstance));
    Container shippedCell = (Container) shippedSection("gridSection").getChildren().get(0);
    ApplicationDescription news = new ApplicationDescription(null, null, 10L, null, null, null, null, null, null);
    ApplicationDescription links = new ApplicationDescription(null, "layout/Links", null, "Links", null, DisplayMode.HIDE_MOBILE, null, null, null);
    SectionDescription grid = new SectionDescription(null,
                                                     SectionType.GRID,
                                                     3,
                                                     2,
                                                     null,
                                                     List.of(new CellDescription(null, 1, 1, null, 2, news),
                                                             new CellDescription(null, 2, 3, null, null, links)),
                                                     null,
                                                     null);
    LayoutModel result = toPageLayout(List.of(grid), storedPage());
    LayoutModel written = result.getChildren().get(0).getChildren().get(0);
    assertEquals(LayoutDescriptionService.GRID_TEMPLATE, written.getTemplate());
    assertEquals("d-flex flex-column d-md-grid grid-cols grid-cols-md-3 grid-cols-lg-3 grid-cols-xl-3 grid-rows grid-rows-md-2 grid-rows-lg-2 grid-rows-xl-2",
                 written.getCssClass());
    assertEquals(5, written.getChildren().size());
    LayoutModel first = written.getChildren().get(0);
    assertEquals("grid-cell grid-cell-colspan grid-cell-colspan-md-2 grid-cell-colspan-lg-2 grid-cell-colspan-xl-2 grid-cell-rowspan grid-cell-rowspan-md-1 grid-cell-rowspan-lg-1 grid-cell-rowspan-xl-1",
                 first.getCssClass());
    assertEquals("content/NewsListView", first.getChildren().get(0).getContentId());
    assertEquals(shippedCell.getCssClass().trim(), written.getChildren().get(1).getCssClass());
    assertTrue(written.getChildren().get(1).getChildren().isEmpty());
    LayoutModel last = written.getChildren().get(4);
    assertEquals("Links", last.getChildren().get(0).getTitle());
    assertTrue(last.getChildren().get(0).getCssClass().contains(LayoutDescriptionService.HIDE_MOBILE_TOKEN));

    SectionDescription read = descriptionService.toPageDescription(result.toPage(), PAGE_REF, LayoutVersion.DRAFT).sections().get(0);
    assertEquals(SectionType.GRID, read.type());
    assertEquals(3, read.columns());
    assertEquals(2, read.rows());
    assertEquals(5, read.cells().size());
    assertEquals(1, read.cells().get(0).row());
    assertEquals(1, read.cells().get(0).column());
    assertEquals(2, read.cells().get(0).columnSpan());
    assertEquals("content/NewsListView", read.cells().get(0).application().contentId());
    assertNull(read.cells().get(1).application());
    assertEquals(1, read.cells().get(1).row());
    assertEquals(3, read.cells().get(1).column());
    assertEquals(2, read.cells().get(4).row());
    assertEquals(3, read.cells().get(4).column());
    assertEquals("Links", read.cells().get(4).application().title());
    assertEquals(DisplayMode.HIDE_MOBILE, read.cells().get(4).application().display());
  }

  @Test
  public void pageLayoutRefusesEachValueOutsideTheGrammar() throws Exception {
    ApplicationDescription news = new ApplicationDescription(null, null, 10L, null, null, null, null, null, null);
    assertPageRefused(IllegalArgumentException.class, PageLayoutAssembler.SECTIONS_NOT_ACCEPTED, Collections.nCopies(21, dynamic(1, null)));
    assertPageRefused(IllegalArgumentException.class, PageLayoutAssembler.SECTIONS_NOT_ACCEPTED, Collections.singletonList(null));
    assertPageRefused(IllegalArgumentException.class,
                      PageLayoutAssembler.ELEMENTS_NOT_ACCEPTED,
                      Collections.nCopies(20, dynamic(1, List.of(Collections.nCopies(10, news)))));
    assertPageRefused(IllegalArgumentException.class,
                      PageLayoutAssembler.TYPE_NOT_ACCEPTED,
                      List.of(new SectionDescription(null, null, 1, null, null, null, null, null)));
    assertPageRefused(IllegalArgumentException.class, PageLayoutAssembler.COLUMNS_NOT_ACCEPTED, List.of(dynamic(5, null)));
    assertPageRefused(IllegalArgumentException.class, PageLayoutAssembler.COLUMNS_NOT_ACCEPTED, List.of(dynamic(null, null)));
    assertPageRefused(IllegalArgumentException.class, PageLayoutAssembler.COLUMNS_CONTENT_NOT_ACCEPTED, List.of(dynamic(2, List.of(List.of()))));
    assertPageRefused(IllegalArgumentException.class,
                      PageLayoutAssembler.ROWS_NOT_ACCEPTED,
                      List.of(new SectionDescription(null, SectionType.DYNAMIC, 1, 1, null, null, null, null)));
    assertPageRefused(IllegalArgumentException.class,
                      PageLayoutAssembler.CELLS_NOT_ACCEPTED,
                      List.of(new SectionDescription(null, SectionType.DYNAMIC, 1, null, null, List.of(), null, null)));
    assertPageRefused(IllegalArgumentException.class,
                      PageLayoutAssembler.COLUMNS_CONTENT_NOT_ACCEPTED,
                      List.of(new SectionDescription(null, SectionType.GRID, 1, 1, List.of(), null, null, null)));
    assertPageRefused(IllegalArgumentException.class, PageLayoutAssembler.COLUMNS_NOT_ACCEPTED, List.of(grid(13, 1)));
    assertPageRefused(IllegalArgumentException.class, PageLayoutAssembler.ROWS_NOT_ACCEPTED, List.of(grid(1, 0)));
    assertPageRefused(IllegalArgumentException.class, PageLayoutAssembler.CELLS_NOT_ACCEPTED, List.of(grid(2, 2, new CellDescription(null, 3, 1, null, null, null))));
    assertPageRefused(IllegalArgumentException.class, PageLayoutAssembler.CELLS_NOT_ACCEPTED, List.of(grid(2, 2, new CellDescription(null, 1, 2, null, 2, null))));
    assertPageRefused(IllegalArgumentException.class,
                      PageLayoutAssembler.CELLS_NOT_ACCEPTED,
                      List.of(grid(2, 2, new CellDescription(null, 1, 1, null, 2, null), new CellDescription(null, 1, 2, null, null, null))));
    assertPageRefused(IllegalArgumentException.class,
                      PageLayoutAssembler.CELL_TAKEN,
                      List.of(grid(2, 2, new CellDescription(null, 1, 1, null, null, null), new CellDescription(null, 1, 1, null, null, news))));
    assertPageRefused(IllegalArgumentException.class,
                      PageLayoutAssembler.DISPLAY_NOT_ACCEPTED,
                      List.of(new SectionDescription(null, SectionType.GRID, 1, 1, null, null, null, DisplayMode.HIDE_MOBILE)));
    assertPageRefused(ObjectNotFoundException.class,
                      PageLayoutAssembler.SECTION_NOT_FOUND,
                      List.of(new SectionDescription("999", SectionType.DYNAMIC, 1, null, null, null, null, null)));
    assertPageRefused(ObjectNotFoundException.class, PageLayoutAssembler.CELL_NOT_FOUND, List.of(grid(1, 1, new CellDescription("999", 1, 1, null, null, null))));
    Container dynamic = flexSection("1", "2");
    String flexCellId = ((Container) dynamic.getChildren().get(0)).getStorageId();
    SectionDescription keptDynamic = new SectionDescription(dynamic.getStorageId(), SectionType.DYNAMIC, 3, null, null, null, null, null);
    SectionDescription takesFlexCell = grid(1, 1, new CellDescription(flexCellId, 1, 1, null, null, null));
    assertPageRefused(IllegalArgumentException.class, PageLayoutAssembler.CELL_ID_NOT_ACCEPTED, List.of(takesFlexCell, keptDynamic), storedPage(dynamic));
    SectionDescription narrowedDynamic = new SectionDescription(dynamic.getStorageId(), SectionType.DYNAMIC, 2, null, null, null, null, null);
    assertPageRefused(IllegalArgumentException.class, PageLayoutAssembler.CELL_ID_NOT_ACCEPTED, List.of(narrowedDynamic, takesFlexCell), storedPage(dynamic));
    assertPageRefused(IllegalArgumentException.class,
                      PageLayoutAssembler.APPLICATIONS_NOT_ACCEPTED,
                      List.of(dynamic(1, List.of(List.of(new ApplicationDescription(null, null, null, null, null, null, null, null, null))))));
    assertPageRefused(IllegalArgumentException.class,
                      PageLayoutAssembler.APPLICATIONS_NOT_ACCEPTED,
                      List.of(dynamic(1, List.of(List.of(new ApplicationDescription(null, null, 10L, null, null, null, Map.of("k", "v"), null, null))))));
    assertPageRefused(ObjectNotFoundException.class,
                      PageLayoutAssembler.APPLICATION_NOT_FOUND,
                      List.of(dynamic(1, List.of(List.of(new ApplicationDescription("999", null, null, null, null, null, null, null, null))))));
    Page pageItself = storedPage(flexSection("1", "2"));
    assertPageRefused(ObjectNotFoundException.class,
                      PageLayoutAssembler.APPLICATION_NOT_FOUND,
                      List.of(dynamic(1, List.of(List.of(new ApplicationDescription(pageItself.getStorageId(), null, null, null, null, null, null, null, null))))),
                      pageItself);
    String sectionId = ((Container) pageItself.getChildren().get(0)).getChildren().get(0).getStorageId();
    assertPageRefused(ObjectNotFoundException.class,
                      PageLayoutAssembler.APPLICATION_NOT_FOUND,
                      List.of(dynamic(1, List.of(List.of(new ApplicationDescription(sectionId, null, null, null, null, null, null, null, null))))),
                      pageItself);
    Container templateLess = container(null, null);
    Page withTemplateLessContainer = storedPage(templateLess);
    assertPageRefused(ObjectNotFoundException.class,
                      PageLayoutAssembler.APPLICATION_NOT_FOUND,
                      List.of(dynamic(1, List.of(List.of(new ApplicationDescription(templateLess.getStorageId(), null, null, null, null, null, null, null, null))))),
                      withTemplateLessContainer);
    instance(10L, "content/NewsListView", "News");
    assertPageRefused(IllegalArgumentException.class,
                      PageLayoutAssembler.TITLE_NOT_ACCEPTED,
                      List.of(dynamic(1, List.of(List.of(new ApplicationDescription(null, null, 10L, "x".repeat(201), null, null, null, null, null))))));
    verify(portletInstanceService, never()).expandPortletPreferences(any(), any());
  }

  @Test
  public void keptSectionKeepsItsCellsAndHiddenWindowsStayPinnedOrRefuseTheCall() throws Exception {
    Container section = flexSection("7", "8");
    Container hiddenCell = (Container) section.getChildren().get(1);
    Application hidden = (Application) hiddenCell.getChildren().get(0);
    when(aclService.hasAccessPermission(hidden, USER)).thenReturn(false);
    ApplicationDescription shown = new ApplicationDescription("8", null, null, null, null, null, null, null, null);
    SectionDescription kept = new SectionDescription(section.getStorageId(),
                                                     SectionType.DYNAMIC,
                                                     3,
                                                     null,
                                                     List.of(List.of(), List.of(shown), List.of()),
                                                     null,
                                                     null,
                                                     null);
    LayoutModel result = toPageLayout(List.of(kept), storedPage(section));
    LayoutModel written = result.getChildren().get(0).getChildren().get(0);
    assertEquals(section.getStorageId(), written.getStorageId());
    assertEquals(hiddenCell.getStorageId(), written.getChildren().get(1).getStorageId());
    List<LayoutModel> column = written.getChildren().get(1).getChildren();
    assertEquals(2, column.size());
    assertEquals("7", column.get(0).getStorageId());
    assertEquals("8", column.get(1).getStorageId());
    assertTrue(written.getChildren().get(0).getChildren().isEmpty());

    section = flexSection("7", "8");
    hidden = (Application) ((Container) section.getChildren().get(1)).getChildren().get(0);
    when(aclService.hasAccessPermission(hidden, USER)).thenReturn(false);
    SectionDescription narrowed = new SectionDescription(section.getStorageId(), SectionType.DYNAMIC, 2, null, null, null, null, null);
    String keepSection = String.format(PageLayoutAssembler.KEEP_SECTION_FORMAT, section.getStorageId(), 3);
    assertPageRefused(IllegalAccessException.class, keepSection, List.of(narrowed), storedPage(section));
    assertPageRefused(IllegalAccessException.class, keepSection, List.of(), storedPage(section));
    assertPageRefused(IllegalArgumentException.class,
                      PageLayoutAssembler.SECTION_ID_NOT_ACCEPTED,
                      List.of(new SectionDescription(section.getStorageId(), SectionType.GRID, 1, 1, null, null, null, null)),
                      storedPage(section));
    assertPageRefused(ObjectNotFoundException.class,
                      PageLayoutAssembler.APPLICATION_NOT_FOUND,
                      List.of(dynamic(1, List.of(List.of(new ApplicationDescription("7", null, null, null, null, null, null, null, null))))),
                      storedPage(section));
    when(aclService.hasAccessPermission(section.getChildren().get(0), USER)).thenReturn(false);
    assertPageRefused(IllegalAccessException.class, PageLayoutAssembler.PAGE_LAYOUT_HIDDEN, List.of(kept), storedPage(section));

    Container grid = container(LayoutDescriptionService.GRID_TEMPLATE,
                               "d-flex flex-column d-md-grid grid-cols grid-cols-xl-2 grid-rows grid-rows-xl-1");
    Container pinnedCell = cell("grid-cell");
    Application pinned = application("9", null, null);
    children(pinnedCell, pinned);
    children(grid, pinnedCell, cell("grid-cell"));
    when(aclService.hasAccessPermission(pinned, USER)).thenReturn(false);
    SectionDescription taken = grid(2, 1, new CellDescription(pinnedCell.getStorageId(), 1, 1, null, null, shown));
    assertPageRefused(IllegalArgumentException.class, PageLayoutAssembler.CELL_TAKEN, List.of(taken), storedPage(grid));
    assertPageRefused(IllegalAccessException.class,
                      String.format(PageLayoutAssembler.KEEP_CELL_FORMAT, pinnedCell.getStorageId()),
                      List.of(grid(2, 1)),
                      storedPage(grid));
    SectionDescription keptCell = grid(2, 1, new CellDescription(pinnedCell.getStorageId(), 1, 1, null, null, null));
    LayoutModel gridResult = toPageLayout(List.of(keptCell), storedPage(grid));
    LayoutModel writtenCell = gridResult.getChildren().get(0).getChildren().get(0).getChildren().get(0);
    assertEquals(pinnedCell.getStorageId(), writtenCell.getStorageId());
    assertEquals("9", writtenCell.getChildren().get(0).getStorageId());
  }

  /**
   * Two hidden windows at the head of a column come back in their stored
   * order, which rests on the hidden windows being collected in tree order:
   * the ids are chosen so that a hash-ordered walk reverses them whatever
   * the table size a two-entry map takes (4 or 16 buckets)
   */
  @Test
  public void hiddenWindowsOfOneColumnKeepTheirStoredOrder() throws Exception {
    String cellClass = "flex-cell grid-cell-colspan grid-cell-colspan-xl-12 grid-cell-rowspan grid-cell-rowspan-xl-1";
    Container section = container(LayoutDescriptionService.FLEX_TEMPLATE, FLEX_CLASS);
    Container column = cell(cellClass);
    Application firstHidden = application("9", null, null);
    Application secondHidden = application("8", null, null);
    children(column, firstHidden, secondHidden, application("5", null, null), application("6", null, null));
    children(section, column);
    when(aclService.hasAccessPermission(firstHidden, USER)).thenReturn(false);
    when(aclService.hasAccessPermission(secondHidden, USER)).thenReturn(false);
    SectionDescription kept = new SectionDescription(section.getStorageId(),
                                                     SectionType.DYNAMIC,
                                                     1,
                                                     null,
                                                     List.of(List.of(new ApplicationDescription("6", null, null, null, null, null, null, null, null),
                                                                     new ApplicationDescription("5", null, null, null, null, null, null, null, null))),
                                                     null,
                                                     null,
                                                     null);
    LayoutModel result = toPageLayout(List.of(kept), storedPage(section));
    List<LayoutModel> written = result.getChildren().get(0).getChildren().get(0).getChildren().get(0).getChildren();
    assertEquals(List.of("9", "8", "6", "5"), written.stream().map(LayoutModel::getStorageId).toList());
  }

  /**
   * A dynamic section the editor resized to unequal columns and made not
   * sticky, read and resent as get_page_layout returned it, keeps both: the
   * description carries neither
   */
  @Test
  public void keptDynamicSectionKeepsItsColumnWidthsAndItsStickyChoice() throws Exception {
    Container section = container(LayoutDescriptionService.FLEX_TEMPLATE, PageLayoutAssembler.FLEX_SECTION_CLASS_NOT_STICKY);
    String wide = "flex-cell grid-cell-colspan grid-cell-colspan-md-8 grid-cell-colspan-lg-8 grid-cell-colspan-xl-8 grid-cell-rowspan grid-cell-rowspan-md-1 grid-cell-rowspan-lg-1 grid-cell-rowspan-xl-1";
    String narrow = "flex-cell grid-cell-colspan grid-cell-colspan-md-4 grid-cell-colspan-lg-4 grid-cell-colspan-xl-4 grid-cell-rowspan grid-cell-rowspan-md-1 grid-cell-rowspan-lg-1 grid-cell-rowspan-xl-1";
    children(section, cell(wide), cell(narrow));
    SectionDescription read = descriptionService.toPageDescription(storedPage(section), PAGE_REF, LayoutVersion.DRAFT).sections().get(0);
    assertEquals(2, read.columns());

    LayoutModel result = toPageLayout(List.of(read), storedPage(section));
    LayoutModel written = result.getChildren().get(0).getChildren().get(0);
    assertEquals(PageLayoutAssembler.FLEX_SECTION_CLASS_NOT_STICKY, written.getCssClass());
    assertEquals(wide, written.getChildren().get(0).getCssClass());
    assertEquals(narrow, written.getChildren().get(1).getCssClass());

    LayoutModel fresh = toPageLayout(List.of(dynamic(2, null)), storedPage()).getChildren().get(0).getChildren().get(0);
    assertEquals(PageLayoutAssembler.FLEX_SECTION_CLASS, fresh.getCssClass());
    assertEquals(6, descriptionService.breakpointValue(fresh.getChildren().get(0).getCssClass(), LayoutDescriptionService.CELL_COLSPAN_PREFIX));

    Container stickySection = container(LayoutDescriptionService.FLEX_TEMPLATE, PageLayoutAssembler.FLEX_SECTION_CLASS + " hidden-sm-and-down");
    children(stickySection, cell(wide), cell(narrow));
    SectionDescription widened = new SectionDescription(stickySection.getStorageId(), SectionType.DYNAMIC, 3, null, null, null, null, null);
    LayoutModel keptSticky = toPageLayout(List.of(widened), storedPage(stickySection)).getChildren().get(0).getChildren().get(0);
    assertEquals(PageLayoutAssembler.FLEX_SECTION_CLASS + " " + LayoutDescriptionService.HIDE_MOBILE_TOKEN, keptSticky.getCssClass());
    assertEquals(3, keptSticky.getChildren().size());
    assertEquals(4, descriptionService.breakpointValue(keptSticky.getChildren().get(0).getCssClass(), LayoutDescriptionService.CELL_COLSPAN_PREFIX));

    Container emptySection = container(LayoutDescriptionService.FLEX_TEMPLATE, PageLayoutAssembler.FLEX_SECTION_CLASS_NOT_STICKY);
    SectionDescription keptEmpty = new SectionDescription(emptySection.getStorageId(), SectionType.DYNAMIC, 1, null, null, null, null, null);
    LayoutModel stillNotSticky = toPageLayout(List.of(keptEmpty), storedPage(emptySection)).getChildren().get(0).getChildren().get(0);
    assertEquals(PageLayoutAssembler.FLEX_SECTION_CLASS_NOT_STICKY, stillNotSticky.getCssClass());
    assertEquals(1, stillNotSticky.getChildren().size());
  }

  @Test
  public void aPageWriteKeepsTheKeptWindowsIdsAndTheirPersistentState() throws Exception {
    SectionDescription kept = new SectionDescription(null,
                                                     SectionType.DYNAMIC,
                                                     3,
                                                     null,
                                                     List.of(List.of(new ApplicationDescription("1", null, null, null, null, null, null, null, null)),
                                                             List.of(),
                                                             List.of()),
                                                     null,
                                                     null,
                                                     null);
    Container section = flexSection("1", "2");
    SectionDescription keptAgain = new SectionDescription(section.getStorageId(),
                                                          kept.type(),
                                                          kept.columns(),
                                                          null,
                                                          kept.columnsContent(),
                                                          null,
                                                          null,
                                                          null);
    LayoutModel later = toPageLayout(List.of(keptAgain), storedPage(section));
    LayoutModel keptWindow = later.getChildren().get(0).getChildren().get(0).getChildren().get(0).getChildren().get(0);
    assertEquals("1", keptWindow.getStorageId());
    Application persistent = (Application) ((Container) ((Container) ((Container) later.toPage().getChildren().get(0)).getChildren().get(0)).getChildren().get(0)).getChildren().get(0);
    assertTrue(persistent.getState() instanceof PersistentApplicationState);
  }

  @Test
  public void emptySectionsEmptyThePageAndAPageWithoutTheEditorsParentIsRebuilt() throws Exception {
    Container legacy = container("system:/groovy/portal/webui/container/UIContainer.gtmpl", null);
    children(legacy, application("9", null, null));
    Page stored = new Page("page");
    children(stored, legacy);
    LayoutModel result = toPageLayout(List.of(), stored);
    assertEquals(1, result.getChildren().size());
    assertEquals(EntityMapper.PAGE_LAYOUT_TEMPLATE, result.getChildren().get(0).getTemplate());
    assertTrue(result.getChildren().get(0).getChildren().isEmpty());

    stored = new Page("page");
    legacy = container("system:/groovy/portal/webui/container/UIContainer.gtmpl", null);
    children(legacy, application("9", null, null));
    children(stored, legacy);
    SectionDescription placed = dynamic(1, List.of(List.of(new ApplicationDescription("9", null, null, null, null, null, null, null, null))));
    LayoutModel rebuilt = toPageLayout(List.of(placed), stored);
    assertEquals("9", rebuilt.getChildren().get(0).getChildren().get(0).getChildren().get(0).getChildren().get(0).getStorageId());
    assertEquals(1, rebuilt.getChildren().size());

    stored = new Page("page");
    Container footer = container("system:/groovy/portal/webui/container/UIContainer.gtmpl", null);
    children(footer, application("9", null, null));
    Container parent = container(EntityMapper.PAGE_LAYOUT_TEMPLATE, null);
    children(stored, parent, footer);
    LayoutModel moved = toPageLayout(List.of(placed), stored);
    assertEquals(2, moved.getChildren().size());
    assertEquals("9", moved.getChildren().get(0).getChildren().get(0).getChildren().get(0).getChildren().get(0).getStorageId());
    assertTrue(moved.getChildren().get(1).getChildren().isEmpty());

    stored = new Page("page");
    Container section = flexSection("1", "2");
    Container gridCell = cell("grid-cell");
    Container legacyGrid = container(LayoutDescriptionService.GRID_TEMPLATE,
                                     "d-flex flex-column d-md-grid grid-cols grid-cols-xl-1 grid-rows grid-rows-xl-1");
    children(legacyGrid, gridCell);
    footer = container("system:/groovy/portal/webui/container/UIContainer.gtmpl", null);
    children(footer, section, legacyGrid);
    children(stored, container(EntityMapper.PAGE_LAYOUT_TEMPLATE, null), footer);
    SectionDescription keptSection = new SectionDescription(section.getStorageId(), SectionType.DYNAMIC, 3, null, null, null, null, null);
    SectionDescription keptCell = grid(1, 1, new CellDescription(gridCell.getStorageId(), 1, 1, null, null, null));
    LayoutModel movedContainers = toPageLayout(List.of(keptSection, keptCell), stored);
    List<LayoutModel> sections = movedContainers.getChildren().get(0).getChildren();
    assertEquals(section.getStorageId(), sections.get(0).getStorageId());
    assertEquals(gridCell.getStorageId(), sections.get(1).getChildren().get(0).getStorageId());
    assertEquals(1, movedContainers.getChildren().get(1).getChildren().size());
    assertTrue(movedContainers.getChildren().get(1).getChildren().get(0).getChildren().isEmpty());

    stored = new Page("page");
    legacy = container("system:/groovy/portal/webui/container/UIContainer.gtmpl", null);
    Application hidden = application("9", null, null);
    children(legacy, hidden);
    children(stored, legacy);
    when(aclService.hasAccessPermission(hidden, USER)).thenReturn(false);
    assertPageRefused(IllegalAccessException.class, PageLayoutAssembler.PAGE_LAYOUT_HIDDEN, List.of(), stored);

    Container editorSection = flexSection("7", "8");
    Application hiddenInSection = (Application) ((Container) editorSection.getChildren().get(1)).getChildren().get(0);
    when(aclService.hasAccessPermission(hiddenInSection, USER)).thenReturn(false);
    Container foreign = container("system:/groovy/portal/webui/container/UIContainer.gtmpl", null);
    Container mixedParent = container(EntityMapper.PAGE_LAYOUT_TEMPLATE, null);
    children(mixedParent, editorSection, foreign);
    Page mixed = new Page("page");
    children(mixed, mixedParent);
    assertFalse(descriptionService.toPageDescription(mixed, PAGE_REF, LayoutVersion.DRAFT).editorCompatible());
    assertPageRefused(IllegalAccessException.class,
                      String.format(PageLayoutAssembler.KEEP_SECTION_FORMAT, editorSection.getStorageId(), 3),
                      List.of(),
                      mixed);
    SectionDescription keptEditorSection = new SectionDescription(editorSection.getStorageId(), SectionType.DYNAMIC, 3, null, null, null, null, null);
    LayoutModel resent = toPageLayout(List.of(keptEditorSection), mixed);
    assertEquals(1, resent.getChildren().get(0).getChildren().size());
    assertEquals("7", resent.getChildren().get(0).getChildren().get(0).getChildren().get(1).getChildren().get(0).getStorageId());
  }

  @Test
  public void sitesAreThePortalSitesWithoutAKeyword() {
    PortalConfig visible = new PortalConfig("portal", "visible", "portal_1");
    visible.setLabel("Visible");
    visible.setDisplayOrder(2);
    PortalConfig forbidden = new PortalConfig("portal", "forbidden", "portal_2");
    PortalConfig first = new PortalConfig("portal", "first", "portal_3");
    first.setDisplayOrder(1);
    PortalConfig alpha = new PortalConfig("portal", "alpha", "portal_4");
    alpha.setLabel("Alpha");
    alpha.setDisplayOrder(2);
    when(layoutService.getSites(argThat((SiteFilter f) -> f != null && f.getSiteType() == SiteType.PORTAL))).thenReturn(List.of(visible,
                                                                                                                                forbidden,
                                                                                                                                alpha,
                                                                                                                                first));
    when(aclService.canViewSite(any(), eq(USER))).thenReturn(true);
    when(aclService.canViewSite(forbidden.getSiteKey(), USER)).thenReturn(false);

    List<SiteSummary> sites = descriptionService.describeSites(USER, " ");

    assertEquals(List.of("first", "alpha", "visible"), sites.stream().map(SiteSummary::name).toList());
    assertEquals("Visible", sites.get(2).label());
    assertEquals("portal", sites.get(0).type());
    verify(layoutService).getSites(argThat((SiteFilter f) -> f.getSiteType() == SiteType.PORTAL && f.isExcludeSpaceSites()));
    verify(layoutService, never()).getSiteNames(any(), anyInt(), anyInt());
  }

  @Test
  public void keywordAddsTheMatchingGroupSitesWithoutLoadingTheOthers() {
    PortalConfig portal = new PortalConfig("portal", "intranet", "portal_1");
    portal.setLabel("Marketing portal");
    PortalConfig otherPortal = new PortalConfig("portal", "public", "portal_2");
    when(layoutService.getSites(argThat((SiteFilter f) -> f != null && f.getSiteType() == SiteType.PORTAL))).thenReturn(List.of(portal, otherPortal));
    when(layoutService.getSiteNames(SiteType.SPACE, 0, 200)).thenReturn(List.of("/spaces/marketing", "/spaces/sales", "/spaces/marketing_private"));
    when(layoutService.getSiteNames(SiteType.GROUP, 0, 200)).thenReturn(List.of("/spaces/marketing", "/platform/marketing-team", "/platform/users"));
    PortalConfig marketing = new PortalConfig("group", "/spaces/marketing", "group_3");
    PortalConfig marketingPrivate = new PortalConfig("group", "/spaces/marketing_private", "group_4");
    PortalConfig team = new PortalConfig("group", "/platform/marketing-team", "group_5");
    when(layoutService.getPortalConfig(SiteKey.group("/spaces/marketing"))).thenReturn(marketing);
    when(layoutService.getPortalConfig(SiteKey.group("/spaces/marketing_private"))).thenReturn(marketingPrivate);
    when(layoutService.getPortalConfig(SiteKey.group("/platform/marketing-team"))).thenReturn(team);
    when(aclService.canViewSite(portal.getSiteKey(), USER)).thenReturn(true);
    when(aclService.canViewSite(marketing.getSiteKey(), USER)).thenReturn(true);
    when(aclService.canViewSite(marketingPrivate.getSiteKey(), USER)).thenReturn(false);
    when(aclService.canViewSite(team.getSiteKey(), USER)).thenReturn(true);

    List<SiteSummary> sites = descriptionService.describeSites(USER, "MARKET");

    assertEquals(3, sites.size());
    assertEquals("intranet", sites.get(0).name());
    assertEquals("/spaces/marketing", sites.get(1).name());
    assertEquals("group", sites.get(1).type());
    assertEquals("/platform/marketing-team", sites.get(2).name());
    verify(layoutService, never()).getPortalConfig(SiteKey.group("/spaces/sales"));
    verify(layoutService, never()).getPortalConfig(SiteKey.group("/platform/users"));
    verify(layoutService, times(1)).getPortalConfig(SiteKey.group("/spaces/marketing"));
    assertTrue(descriptionService.describeSites(USER, "spaces").stream().noneMatch(site -> "group".equals(site.type())));
    verify(layoutService, never()).getSites(argThat((SiteFilter f) -> f.getSiteType() == SiteType.GROUP));
    verify(layoutService, times(2)).getSites(argThat((SiteFilter f) -> f.getSiteType() == SiteType.PORTAL && f.isExcludeSpaceSites()));
  }

  @Test
  public void groupSiteLookupsAreCappedAndPagedWhateverTheUserMayView() {
    when(layoutService.getSites(any())).thenReturn(List.of());
    List<String> firstPage = new ArrayList<>();
    for (int i = 0; i < 200; i++) {
      firstPage.add("/spaces/team" + i);
    }
    when(layoutService.getSiteNames(SiteType.SPACE, 0, 200)).thenReturn(firstPage);
    when(layoutService.getSiteNames(SiteType.SPACE, 200, 200)).thenReturn(List.of("/spaces/team200"));
    when(layoutService.getSiteNames(SiteType.GROUP, 0, 200)).thenReturn(List.of("/spaces/team0", "/spaces/team1"));
    when(layoutService.getPortalConfig(any(SiteKey.class))).thenAnswer(i -> new PortalConfig("group", i.getArgument(0, SiteKey.class).getName(), "group_1"));
    when(aclService.canViewSite(any(), eq(USER))).thenReturn(true);

    assertEquals(LayoutDescriptionService.SITE_MATCH_LIMIT, descriptionService.describeSites(USER, "team").size());
    verify(layoutService, times(LayoutDescriptionService.SITE_MATCH_LIMIT)).getPortalConfig(any(SiteKey.class));

    when(aclService.canViewSite(any(), eq(USER))).thenReturn(false);
    assertTrue(descriptionService.describeSites(USER, "team").isEmpty());
    verify(layoutService, times(2 * LayoutDescriptionService.SITE_MATCH_LIMIT)).getPortalConfig(any(SiteKey.class));

    when(aclService.canViewSite(any(), eq(USER))).thenReturn(true);
    assertEquals(11, descriptionService.describeSites(USER, "team19").size());
    verify(layoutService).getSiteNames(SiteType.SPACE, 200, 200);
    verify(layoutService).getSiteNames(SiteType.GROUP, 0, 200);
  }

  @Test
  public void navigationIsDescribedAsTheViewerSeesIt() throws Exception {
    PageKey homeKey = PageKey.parse("portal::test::home");
    PageKey linkKey = PageKey.parse("portal::test::link");
    PageKey secretKey = PageKey.parse("portal::test::secret");
    PageKey childKey = PageKey.parse("portal::test::child");
    NodeContext<NodeContext<Object>> root = node(0L, "default", null, Visibility.DISPLAYED);
    NodeContext<NodeContext<Object>> home = node(1L, "home", homeKey, Visibility.DISPLAYED);
    NodeContext<NodeContext<Object>> child = node(2L, "child", childKey, Visibility.TEMPORAL);
    NodeState childState = child.getState().builder().target("SAME_TAB").build();
    when(child.getState()).thenReturn(childState);
    NodeContext<NodeContext<Object>> link = node(3L, "link", linkKey, Visibility.DISPLAYED);
    NodeContext<NodeContext<Object>> hidden = node(4L, "hidden", homeKey, Visibility.HIDDEN);
    NodeContext<NodeContext<Object>> draft = node(5L, "home_draft_john", homeKey, Visibility.DISPLAYED);
    NodeContext<NodeContext<Object>> secret = node(6L, "secret", secretKey, Visibility.DISPLAYED);
    NodeContext<NodeContext<Object>> group = node(7L, "group", null, Visibility.DISPLAYED);
    nodes(root, home, link, hidden, draft, secret, group);
    nodes(home, child);
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    when(layoutDraftService.isDraftNode(any())).thenAnswer(i -> i.getArgument(0, String.class).contains("_draft_"));
    when(aclService.canEditNavigation(SITE_KEY, USER)).thenReturn(false);
    when(aclService.canViewNavigation(eq(SITE_KEY), any(), eq(USER))).thenReturn(true);
    when(aclService.canViewNavigation(SITE_KEY, secretKey, USER)).thenReturn(false);
    when(navigationLayoutService.getNodeLabels(anyLong(), eq(USER))).thenReturn(nodeLabel("Label"));
    when(navigationLayoutService.getNodeLabels(1L, USER)).thenReturn(nodeLabel("Home"));
    when(navigationLayoutService.getNodeLabels(3L, USER)).thenThrow(new ObjectNotFoundException("gone"));
    PageContext homeContext = new PageContext(homeKey, pageState("PAGE", null, "*:/platform/users", "Everyone"));
    PageContext linkContext = new PageContext(linkKey, pageState("LINK", "https://meeds.io", "*:/platform/administrators"));
    when(layoutService.getPageContext(homeKey)).thenReturn(homeContext);
    when(layoutService.getPageContext(linkKey)).thenReturn(linkContext);
    when(layoutService.getPageContext(childKey)).thenReturn(null);

    List<NavigationItemDescription> items = descriptionService.describeNavigation(SITE_KEY, true, USER);

    assertEquals(3, items.size());
    NavigationItemDescription homeItem = items.get(0);
    assertEquals(1L, homeItem.nodeId());
    assertEquals("Home", homeItem.name());
    assertEquals(Map.of("en", "Home"), homeItem.labels());
    assertEquals("home", homeItem.urlName());
    assertEquals(NavigationItemType.PAGE, homeItem.type());
    assertEquals("portal::test::home", homeItem.pageRef());
    assertEquals("new_tab", homeItem.target());
    assertTrue(homeItem.visible());
    assertNull(homeItem.scheduled());
    assertEquals(List.of("Everyone"), homeItem.accessPermissions());
    assertEquals("*:/platform/users", homeItem.editPermission());
    assertEquals(1, homeItem.children().size());
    NavigationItemDescription childItem = homeItem.children().get(0);
    assertEquals("1970-01-01T00:00:01Z", childItem.scheduled().start());
    assertEquals("1970-01-01T00:00:02Z", childItem.scheduled().end());
    assertNull(childItem.accessPermissions());
    NavigationItemDescription linkItem = items.get(1);
    assertEquals(NavigationItemType.LINK, linkItem.type());
    assertEquals("Label", linkItem.name());
    assertNull(linkItem.labels());
    assertEquals("https://meeds.io", linkItem.url());
    assertEquals("new_tab", linkItem.target());
    assertEquals("same_tab", homeItem.children().get(0).target());
    NavigationItemDescription groupItem = items.get(2);
    assertEquals(NavigationItemType.GROUP, groupItem.type());
    assertNull(groupItem.pageRef());
    assertNull(groupItem.target());
    assertTrue(groupItem.children().isEmpty());
  }

  @Test
  public void oneItemIsDescribedToItsWriterWithItsChildrenAndWithoutTheViewFilter() throws Exception {
    PageKey pageKey = PageKey.parse("portal::test::team");
    NodeContext<NodeContext<Object>> root = node(0L, "default", null, Visibility.DISPLAYED);
    NodeContext<NodeContext<Object>> team = node(5L, "team", pageKey, Visibility.HIDDEN);
    NodeContext<NodeContext<Object>> child = node(6L, "child", null, Visibility.DISPLAYED);
    NodeContext<NodeContext<Object>> draft = node(7L, "team_draft_john", pageKey, Visibility.DRAFT);
    nodes(root, team, draft);
    nodes(team, child);
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    when(layoutDraftService.isDraftNode("team_draft_john")).thenReturn(true);
    lenient().when(navigationLayoutService.getNodeLabels(anyLong(), eq(USER))).thenReturn(nodeLabel("Label"));
    when(navigationLayoutService.getNodeLabels(5L, USER)).thenThrow(new IllegalAccessException("no view right after the write"));
    PageContext teamContext = new PageContext(pageKey, pageState("PAGE", null, "*:/platform/users", "*:/platform/administrators"));
    when(layoutService.getPageContext(pageKey)).thenReturn(teamContext);
    when(aclService.canViewNavigation(eq(SITE_KEY), any(), eq(USER))).thenReturn(true);
    when(aclService.canViewNavigation(SITE_KEY, pageKey, USER)).thenReturn(false);
    when(aclService.canEditNavigation(SITE_KEY, USER)).thenReturn(true);

    NavigationItemDescription item = descriptionService.describeNavigationItem(SITE_KEY, 5L, USER);
    assertNotNull(item);
    assertEquals(5L, item.nodeId());
    assertEquals("team", item.urlName());
    assertEquals("Label", item.name());
    assertNull(item.labels());
    assertEquals("Label", item.children().get(0).name());
    assertFalse(item.visible());
    // the page's details follow the view right the permissions just written
    // took from the writer, as the labels do
    assertNull(item.accessPermissions());
    assertNull(item.editPermission());
    assertEquals(1, item.children().size());
    assertEquals(6L, item.children().get(0).nodeId());

    assertNull(descriptionService.describeNavigationItem(SITE_KEY, 7L, USER));
    assertNull(descriptionService.describeNavigationItem(SITE_KEY, 8L, USER));
    when(aclService.canEditNavigation(SiteKey.portal("empty"), USER)).thenReturn(true);
    assertNull(descriptionService.describeNavigationItem(SiteKey.portal("empty"), 5L, USER));
    when(aclService.canEditNavigation(SITE_KEY, USER)).thenReturn(false);
    assertThrows(IllegalAccessException.class, () -> descriptionService.describeNavigationItem(SITE_KEY, 5L, USER));
  }

  /**
   * An editor of the site's navigation is shown a page's link address and
   * permissions only when they may view the page: an item whose page they may
   * not view reads as one whose page does not exist
   */
  @Test
  public void anItemIsDescribedWithItsPageDetailsOnlyToAUserWhoMayViewThePage() throws Exception {
    PageKey linkKey = PageKey.parse("portal::test::link");
    NodeContext<NodeContext<Object>> root = node(0L, "default", null, Visibility.DISPLAYED);
    NodeContext<NodeContext<Object>> link = node(5L, "link", linkKey, Visibility.DISPLAYED);
    nodes(root, link);
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    lenient().when(navigationLayoutService.getNodeLabels(anyLong(), eq(USER))).thenReturn(nodeLabel("Label"));
    PageContext linkContext = new PageContext(linkKey, pageState("LINK", "https://meeds.io", "*:/platform/administrators", "*:/platform/users"));
    when(layoutService.getPageContext(linkKey)).thenReturn(linkContext);
    when(aclService.canEditNavigation(SITE_KEY, USER)).thenReturn(true);

    when(aclService.canViewPage(linkKey, USER)).thenReturn(false);
    NavigationItemDescription hidden = descriptionService.describeNavigationItem(SITE_KEY, 5L, USER);
    assertNotNull(hidden);
    assertEquals(5L, hidden.nodeId());
    assertEquals(NavigationItemType.PAGE, hidden.type());
    assertNull(hidden.url());
    assertNull(hidden.accessPermissions());
    assertNull(hidden.editPermission());

    when(aclService.canViewPage(linkKey, USER)).thenReturn(true);
    NavigationItemDescription shown = descriptionService.describeNavigationItem(SITE_KEY, 5L, USER);
    assertEquals(NavigationItemType.LINK, shown.type());
    assertEquals("https://meeds.io", shown.url());
    assertEquals(List.of("*:/platform/users"), shown.accessPermissions());
    assertEquals("*:/platform/administrators", shown.editPermission());
  }

  @Test
  public void hiddenItemsAreDescribedToNavigationEditorsOnly() throws Exception {
    PageKey pageKey = PageKey.parse("portal::test::home");
    NodeContext<NodeContext<Object>> root = node(0L, "default", null, Visibility.DISPLAYED);
    nodes(root, node(4L, "hidden", pageKey, Visibility.HIDDEN), node(8L, "system", pageKey, Visibility.SYSTEM));
    when(navigationService.loadNode(SITE_KEY)).thenReturn(root);
    when(aclService.canViewNavigation(eq(SITE_KEY), any(), eq(USER))).thenReturn(true);
    lenient().when(navigationLayoutService.getNodeLabels(anyLong(), eq(USER))).thenReturn(nodeLabel("Label"));
    PageContext pageContext = new PageContext(pageKey, pageState("PAGE", null, null));
    lenient().when(layoutService.getPageContext(pageKey)).thenReturn(pageContext);

    when(aclService.canEditNavigation(SITE_KEY, USER)).thenReturn(false);
    assertTrue(descriptionService.describeNavigation(SITE_KEY, true, USER).isEmpty());

    when(aclService.canEditNavigation(SITE_KEY, USER)).thenReturn(true);
    assertTrue(descriptionService.describeNavigation(SITE_KEY, false, USER).isEmpty());
    List<NavigationItemDescription> items = descriptionService.describeNavigation(SITE_KEY, true, USER);
    assertEquals(2, items.size());
    items.forEach(item -> assertFalse(item.visible()));
    assertTrue(descriptionService.describeNavigation(SiteKey.portal("empty"), true, USER).isEmpty());
  }

  @Test
  public void applicationsAreDescribedByKeywordAndCategory() {
    PortletInstanceCategory category = new PortletInstanceCategory();
    category.setId(1L);
    category.setName("Content");
    PortletInstance news = instance(10L, 1L, "News list", "Latest news", false);
    PortletInstance disabled = instance(11L, 1L, "News archive", null, true);
    PortletInstance links = instance(12L, 2L, "Links", "Useful links", false);
    when(portletInstanceService.getPortletInstanceCategories(USER, Locale.FRENCH, true)).thenReturn(List.of(category));
    when(portletInstanceService.getPortletInstances(0, USER, Locale.FRENCH, true)).thenReturn(List.of(news, disabled, links));
    when(portletInstanceService.getPortletInstances(2L, USER, Locale.FRENCH, true)).thenReturn(List.of(links));

    List<LayoutApplicationEntry> all = descriptionService.describeApplications(null, null, USER, Locale.FRENCH);
    assertEquals(2, all.size());
    assertEquals("Content", all.get(0).category());
    assertNull(all.get(1).category());
    assertFalse(all.get(0).configurable());

    List<LayoutApplicationEntry> filtered = descriptionService.describeApplications(null, " NEWS ", USER, Locale.FRENCH);
    assertEquals(1, filtered.size());
    assertEquals(10L, filtered.get(0).instanceId());
    assertEquals("content/NewsListView", filtered.get(0).contentId());

    assertEquals(12L, descriptionService.describeApplications(2L, null, USER, Locale.FRENCH).get(0).instanceId());
  }

  @Test
  public void applicationWithoutCatalogInstanceIsListedOnlyWhileNoPlaceableInstanceCarriesIt() {
    PortletInstance news = instance(10L, 1L, "News list", "Latest news", false);
    when(portletInstanceService.getPortletInstances(0, USER, Locale.FRENCH, true)).thenReturn(List.of(news));
    when(portletInstanceService.getPortletInstances(2L, USER, Locale.FRENCH, true)).thenReturn(List.of());
    when(applicationCodeService.newApplications()).thenAnswer(invocation -> List.of(widgetApplication()));

    List<LayoutApplicationEntry> all = descriptionService.describeApplications(null, null, USER, Locale.FRENCH);
    assertEquals(2, all.size());
    LayoutApplicationEntry widget = all.get(1);
    assertNull(widget.instanceId());
    assertEquals(WIDGET_CONTENT_ID, widget.contentId());
    assertEquals("Widget", widget.name());
    assertNull(widget.category());
    assertFalse(widget.configurable());
    assertEquals(WIDGET_CONTENT_ID, descriptionService.describeApplications(null, "widget", USER, Locale.FRENCH).get(0).contentId());
    assertTrue(descriptionService.describeApplications(null, "news", USER, Locale.FRENCH)
                                 .stream()
                                 .noneMatch(entry -> WIDGET_CONTENT_ID.equals(entry.contentId())));
    assertTrue(descriptionService.describeApplications(2L, null, USER, Locale.FRENCH).isEmpty());

    PortletInstance catalogWidget = instance(20L, 1L, "My widget", null, false);
    catalogWidget.setContentId(WIDGET_CONTENT_ID);
    when(portletInstanceService.getPortletInstances(0, USER, Locale.FRENCH, true)).thenReturn(List.of(news, catalogWidget));
    List<LayoutApplicationEntry> withCatalogWidget = descriptionService.describeApplications(null, null, USER, Locale.FRENCH);
    assertEquals(2, withCatalogWidget.size());
    assertEquals(20L, withCatalogWidget.get(1).instanceId());
    assertTrue(descriptionService.describeApplications(null, "news", USER, Locale.FRENCH)
                                 .stream()
                                 .noneMatch(entry -> WIDGET_CONTENT_ID.equals(entry.contentId())));

    catalogWidget.setDisabled(true);
    List<LayoutApplicationEntry> withDisabledCatalogWidget = descriptionService.describeApplications(null, null, USER, Locale.FRENCH);
    assertEquals(2, withDisabledCatalogWidget.size());
    assertNull(withDisabledCatalogWidget.get(1).instanceId());
    verify(portletInstanceService, times(6)).getPortletInstances(0, USER, Locale.FRENCH, true);
  }

  @Test
  public void applicationWithoutCatalogInstanceIsPlacedByContentIdAsANewWindowEachTime() throws Exception {
    when(portletInstanceService.getPortletInstances(0, USER, Locale.ENGLISH, true)).thenReturn(List.of());
    when(applicationCodeService.newApplication(WIDGET_CONTENT_ID)).thenAnswer(invocation -> widgetApplication());
    ApplicationDescription widget = new ApplicationDescription(null, WIDGET_CONTENT_ID, null, null, null, null, null, null, null);

    LayoutModel result = toPageLayout(List.of(dynamic(1, List.of(List.of(widget, widget)))), storedPage());

    List<LayoutModel> windows = result.getChildren().get(0).getChildren().get(0).getChildren().get(0).getChildren();
    assertEquals(2, windows.size());
    for (LayoutModel window : windows) {
      assertEquals(WIDGET_CONTENT_ID, window.getContentId());
      assertEquals("Widget", window.getTitle());
      assertEquals(List.of(new PortletInstancePreference("data.init", "{}")), window.getPreferences());
    }
    assertFalse(windows.get(0).getPreferences() == windows.get(1).getPreferences());
    verify(applicationCodeService, times(2)).newApplication(WIDGET_CONTENT_ID);
  }

  @Test
  public void catalogInstancesOfAnApplicationWithoutCatalogInstanceKeepTheirRule() throws Exception {
    PortletInstance catalogWidget = instance(20L, WIDGET_CONTENT_ID, "My widget");
    when(portletInstanceService.getPortletInstances(0, USER, Locale.ENGLISH, true)).thenReturn(List.of(catalogWidget));
    lenient().when(applicationCodeService.newApplication(WIDGET_CONTENT_ID)).thenAnswer(invocation -> widgetApplication());
    ApplicationDescription widget = new ApplicationDescription(null, WIDGET_CONTENT_ID, null, null, null, null, null, null, null);

    LayoutModel result = toPageLayout(List.of(dynamic(1, List.of(List.of(widget)))), storedPage());
    assertEquals("My widget", result.getChildren().get(0).getChildren().get(0).getChildren().get(0).getChildren().get(0).getTitle());

    PortletInstance secondWidget = instance(21L, WIDGET_CONTENT_ID, "Other widget");
    when(portletInstanceService.getPortletInstances(0, USER, Locale.ENGLISH, true)).thenReturn(List.of(catalogWidget, secondWidget));
    assertPageRefused(IllegalArgumentException.class,
                      LayoutDescriptionService.CONTENT_ID_NOT_ACCEPTED,
                      List.of(dynamic(1, List.of(List.of(widget)))));
    verify(applicationCodeService, never()).newApplication(WIDGET_CONTENT_ID);

    when(portletInstanceService.getPortletInstances(0, USER, Locale.ENGLISH, true)).thenReturn(List.of());
    assertPageRefused(IllegalArgumentException.class,
                      LayoutDescriptionService.CONTENT_ID_NOT_ACCEPTED,
                      List.of(dynamic(1, List.of(List.of(new ApplicationDescription(null, "layout/Links", null, null, null, null, null, null, null))))));
  }

  @Test
  public void configurableApplicationsAreListedWithTheSchemaOfTheirSettings() {
    PortletInstance links = instance(12L, 2L, "Links", "Useful links", false);
    links.setContentId("content/Links");
    when(portletInstanceService.getPortletInstances(0, USER, Locale.FRENCH, true)).thenReturn(List.of(links));
    when(applicationSettingsService.isConfigurable("content/Links", false)).thenReturn(true);
    when(applicationSettingsService.getSettingsSchema("content/Links")).thenReturn(Map.of("type", "object"));

    LayoutApplicationEntry entry = descriptionService.describeApplications(null, null, USER, Locale.FRENCH).get(0);

    assertTrue(entry.configurable());
    assertEquals(Map.of("type", "object"), entry.settingsSchema());
  }

  @Test
  public void widgetCodeIsReadThroughTheCodePluginForTheReaderOnly() {
    Container section = shippedSection("flexSection");
    Application widget = application("20", null, null);
    Application image = application("21", null, null);
    children((Container) section.getChildren().get(0), widget, image);
    Container parent = container(EntityMapper.PAGE_LAYOUT_TEMPLATE, null);
    children(parent, section);
    Page draft = new Page("portal", "test", "home_draft_john");
    children(draft, parent);
    when(layoutService.getId(widget.getState())).thenReturn("ide/WidgetPortlet");
    when(layoutService.getId(image.getState())).thenReturn("content/Image");
    when(applicationCodeService.hasPlugin("ide/WidgetPortlet")).thenReturn(true);
    ApplicationSettingsContext context = new ApplicationSettingsContext();
    when(applicationSettingsService.newContext(widget,
                                               draft.getPageKey(),
                                               SITE_KEY,
                                               SITE_KEY,
                                               PAGE_REF,
                                               true,
                                               USER)).thenReturn(context);
    when(applicationCodeService.read("ide/WidgetPortlet", context)).thenReturn(new ApplicationCode("<b>a</b>", "b{}", "c()"));

    List<ApplicationDescription> read = descriptionService.toPageDescription(draft, PAGE_REF, LayoutVersion.DRAFT, USER)
                                                          .sections()
                                                          .get(0)
                                                          .columnsContent()
                                                          .get(0);
    List<ApplicationDescription> withoutReader = descriptionService.toPageDescription(draft, PAGE_REF, LayoutVersion.DRAFT)
                                                                   .sections()
                                                                   .get(0)
                                                                   .columnsContent()
                                                                   .get(0);

    assertEquals(new WidgetCodeDescription("<b>a</b>", "b{}", "c()"), read.get(0).widgetCode());
    assertNull(read.get(1).widgetCode());
    assertNull(withoutReader.get(0).widgetCode());
    verify(applicationCodeService, times(1)).read(any(), any());
    verify(applicationSettingsService, times(1)).newContext(any(), any(), any(), any(), any(), anyBoolean(), any());
  }

  @Test
  public void configurableApplicationsOfADraftPageAnswerTheSettingsTheirReaderMayRead() {
    Container section = shippedSection("flexSection");
    Application links = application("20", null, null);
    Application image = application("21", null, null);
    children((Container) section.getChildren().get(0), links, image);
    Container parent = container(EntityMapper.PAGE_LAYOUT_TEMPLATE, null);
    children(parent, section);
    Page draft = new Page("portal", "test", "home_draft_john");
    children(draft, parent);
    when(layoutService.getId(links.getState())).thenReturn("content/Links");
    when(layoutService.getId(image.getState())).thenReturn("content/Image");
    when(applicationSettingsService.isConfigurable("content/Links", false)).thenReturn(true);
    ApplicationSettingsContext context = new ApplicationSettingsContext();
    when(applicationSettingsService.newContext(links,
                                               draft.getPageKey(),
                                               SITE_KEY,
                                               SITE_KEY,
                                               PAGE_REF,
                                               true,
                                               USER)).thenReturn(context);
    when(applicationSettingsService.readSettings(context)).thenReturn(Map.of("type", "CARD"));

    List<ApplicationDescription> read = descriptionService.toPageDescription(draft, PAGE_REF, LayoutVersion.DRAFT, USER)
                                                          .sections()
                                                          .get(0)
                                                          .columnsContent()
                                                          .get(0);
    List<ApplicationDescription> withoutReader = descriptionService.toPageDescription(draft, PAGE_REF, LayoutVersion.DRAFT)
                                                                   .sections()
                                                                   .get(0)
                                                                   .columnsContent()
                                                                   .get(0);

    assertTrue(read.get(0).configurable());
    assertEquals(Map.of("type", "CARD"), read.get(0).settings());
    assertFalse(read.get(1).configurable());
    assertNull(read.get(1).settings());
    assertTrue(withoutReader.get(0).configurable());
    assertNull(withoutReader.get(0).settings());
    verify(applicationSettingsService, times(1)).readSettings(any());
  }

  @Test
  public void configurableApplicationsOfASiteContainerAreReadFromTheSiteHoldingTheLayout() {
    Container layout = storedSiteLayout();
    SiteKey draftSiteKey = SiteKey.draft("portal_test_draft_john");
    when(applicationSettingsService.isConfigurable("layout/Test", true)).thenReturn(true);
    when(applicationSettingsService.getSiteHomePageReference(SITE_KEY)).thenReturn("portal::test::home");
    ApplicationSettingsContext context = new ApplicationSettingsContext();
    when(applicationSettingsService.newContext(any(), isNull(), eq(draftSiteKey), eq(SITE_KEY), eq("portal::test::home"), eq(true), eq(USER)))
                                                                                                                                 .thenReturn(context);
    when(applicationSettingsService.readSettings(context)).thenReturn(Map.of("max_apps_to_list", 6));

    SiteDescription description = descriptionService.toSiteDescription(describedPortalSite(), layout, "Test site", null, draftSiteKey, true, USER);

    ApplicationDescription topbarApplication = description.topbars().get(0).columns().get(0).applications().get(0);
    assertTrue(topbarApplication.configurable());
    assertEquals(Map.of("max_apps_to_list", 6), topbarApplication.settings());
    ArgumentCaptor<Application> window = ArgumentCaptor.forClass(Application.class);
    verify(applicationSettingsService, times(2)).newContext(window.capture(),
                                                            isNull(),
                                                            eq(draftSiteKey),
                                                            eq(SITE_KEY),
                                                            eq("portal::test::home"),
                                                            eq(true),
                                                            eq(USER));
    assertEquals(List.of("1", "2"), window.getAllValues().stream().map(Application::getStorageId).sorted().toList());
    verify(applicationSettingsService, times(1)).getSiteHomePageReference(SITE_KEY);
  }

  @Test
  public void gridCellsTakeTheFirstFreePositionTheirSpansLeave() {
    Container section = container(LayoutDescriptionService.GRID_TEMPLATE,
                                  "d-flex flex-column d-md-grid grid-cols grid-cols-md-2 grid-cols-lg-2 grid-cols-xl-2 grid-rows grid-rows-md-2 grid-rows-lg-2 grid-rows-xl-2");
    Container wide = cell("grid-cell grid-cell-colspan grid-cell-colspan-xl-2 grid-cell-rowspan grid-cell-rowspan-xl-1");
    Container second = cell("grid-cell grid-cell-colspan grid-cell-colspan-xl-1 grid-cell-rowspan grid-cell-rowspan-xl-1");
    Container third = cell("grid-cell");
    children(section, wide, second, third);

    List<CellDescription> cells = descriptionService.toPageDescription(page(section), PAGE_REF, LayoutVersion.PUBLISHED)
                                                    .sections()
                                                    .get(0)
                                                    .cells();

    assertEquals(1, cells.get(0).row());
    assertEquals(1, cells.get(0).column());
    assertEquals(2, cells.get(0).columnSpan());
    assertEquals(2, cells.get(1).row());
    assertEquals(1, cells.get(1).column());
    assertEquals(2, cells.get(2).row());
    assertEquals(2, cells.get(2).column());
  }

  @Test
  public void missingGridTokenReadsAsOne() {
    Container section = container(LayoutDescriptionService.GRID_TEMPLATE, "d-flex");
    children(section, cell("grid-cell"));

    SectionDescription grid = descriptionService.toPageDescription(page(section), PAGE_REF, LayoutVersion.PUBLISHED)
                                                .sections()
                                                .get(0);

    assertEquals(1, grid.columns());
    assertEquals(1, grid.rows());
    assertEquals(1, descriptionService.breakpointValue(null, LayoutDescriptionService.GRID_COLUMNS_PREFIX));
  }

  @Test
  public void pageWithoutEditorSectionsIsNotEditorCompatible() {
    Container legacy = container("system:/groovy/portal/webui/container/UIContainer.gtmpl", null);
    Container page = new Container();
    children(page, legacy);

    PageDescription description = descriptionService.toPageDescription(page, PAGE_REF, LayoutVersion.PUBLISHED);

    assertEquals(Boolean.FALSE, description.editorCompatible());
    assertTrue(description.sections().isEmpty());

    Container parent = container(EntityMapper.PAGE_LAYOUT_TEMPLATE, null);
    children(parent, legacy);
    Container other = new Container();
    children(other, parent);
    assertEquals(Boolean.FALSE, descriptionService.toPageDescription(other, PAGE_REF, LayoutVersion.PUBLISHED).editorCompatible());
  }

  @Test
  public void legacyMarginTokensReadAsMargins() {
    Application application = application("42", "mt-3 mb-n2", null);

    ApplicationDescription description = firstApplication(application);

    assertTrue(description.styling().margins().enabled());
    assertEquals(32, description.styling().margins().top());
    assertEquals(12, description.styling().margins().bottom());
    assertNull(description.styling().margins().right());
    assertNull(description.styling().margins().all());
  }

  @Test
  public void displayIsReadFromTheHiddenTokens() {
    assertEquals(DisplayMode.HIDE_MOBILE, firstApplication(application("1", "hidden-sm-and-down", null)).display());
    assertEquals(DisplayMode.HIDE_DESKTOP, firstApplication(application("2", "my-class hidden-md-and-up", null)).display());
    assertEquals(DisplayMode.BOTH, firstApplication(application("3", "my-hidden-sm-and-down-ish", null)).display());

    ModelStyle style = new ModelStyle();
    style.setMobileHidden(true);
    assertEquals(DisplayMode.HIDE_MOBILE, firstApplication(application("4", null, style)).display());

    Container section = container(LayoutDescriptionService.FLEX_TEMPLATE, FLEX_CLASS + " hidden-md-and-up");
    children(section, cell("flex-cell"));
    assertEquals(DisplayMode.HIDE_DESKTOP,
                 descriptionService.toPageDescription(page(section), PAGE_REF, LayoutVersion.PUBLISHED).sections().get(0).display());
  }

  @Test
  public void applicationCarriesItsIdentifiersAndStyling() {
    ModelStyle style = new ModelStyle();
    style.setBorderColor("#000000");
    style.setBorderSize("2");
    style.setBoxShadow("true");
    style.setRadiusTopLeft(8);
    style.setRadiusTopRight(8);
    style.setRadiusBottomRight(8);
    style.setRadiusBottomLeft(8);
    style.setBackgroundColor("#FFFFFF");
    style.setTextTitleColor("#123456");
    style.setTextTitleFontSize("18px");
    style.setTextTitleFontWeight("bold");
    style.setTextFontStyle("italic");
    style.setIconColor("#ABCDEF");
    Application application = application("42", null, style);
    application.setHeight("300px");
    application.setTitle("News");
    when(portletInstanceService.getApplicationPortletInstanceId(42L)).thenReturn(7L);
    when(layoutService.getId(application.getState())).thenReturn("content/NewsListView");

    ApplicationDescription description = firstApplication(application);

    assertEquals("42", description.applicationId());
    assertEquals("content/NewsListView", description.contentId());
    assertEquals(7L, description.instanceId());
    assertEquals("News", description.title());
    assertFalse(description.configurable());
    assertNull(description.settings());
    assertNull(description.widgetCode());
    assertTrue(description.styling().border().enabled());
    assertEquals(2, description.styling().border().size());
    assertEquals(Boolean.TRUE, description.styling().border().shadow());
    assertEquals(8, description.styling().corners().all());
    assertEquals(BackgroundMode.SOLID, description.styling().background().mode());
    assertEquals("#FFFFFF", description.styling().background().color());
    assertEquals(HeightPreset.MEDIUM, description.styling().height().fixed());
    assertNull(description.styling().height().customPx());
    assertEquals(18, description.styling().text().title().size());
    assertEquals(Boolean.TRUE, description.styling().text().title().bold());
    assertEquals(Boolean.TRUE, description.styling().text().content().italic());
    assertEquals("#ABCDEF", description.styling().text().iconColor());
    assertNull(description.styling().text().subtitle());
  }

  /**
   * A text role reads an unset weight or style as null and a stored normal as
   * false: read back and merged, null keeps the element's own default (a title
   * bold by default) where false would store normal over it.
   */
  @Test
  public void textRoleReadsAnUnsetWeightAsNullAndANormalOneAsFalse() {
    ModelStyle style = new ModelStyle();
    style.setTextTitleColor("#123456");
    style.setTextHeaderColor("#654321");
    style.setTextHeaderFontWeight("normal");
    style.setTextHeaderFontStyle("normal");
    Application application = application("42", null, style);
    when(layoutService.getId(application.getState())).thenReturn("content/NewsListView");

    ApplicationDescription description = firstApplication(application);

    assertNull(description.styling().text().title().bold());
    assertNull(description.styling().text().title().italic());
    assertEquals(Boolean.FALSE, description.styling().text().header().bold());
    assertEquals(Boolean.FALSE, description.styling().text().header().italic());
  }

  /**
   * Text whose roles hold nothing but a normal weight or style, and no colour,
   * reads as off, as the editor shows it.
   */
  @Test
  public void textHoldingOnlyNormalWeightsAndStylesReadsAsOff() {
    ModelStyle style = new ModelStyle();
    style.setTextTitleFontWeight("normal");
    style.setTextTitleFontStyle("normal");
    style.setTextHeaderFontWeight("normal");
    style.setTextHeaderFontStyle("normal");
    style.setTextFontWeight("normal");
    style.setTextFontStyle("normal");
    style.setTextSubtitleFontWeight("normal");
    style.setTextSubtitleFontStyle("normal");
    Application application = application("42", null, style);
    when(layoutService.getId(application.getState())).thenReturn("content/NewsListView");

    ApplicationDescription description = firstApplication(application);

    assertFalse(description.styling().text().enabled());
    assertNull(description.styling().text().title());
  }

  @Test
  public void customHeightReadsItsPixels() {
    Application application = application("42", null, null);
    application.setHeight("420");

    assertEquals(HeightPreset.CUSTOM, firstApplication(application).styling().height().fixed());
    assertEquals(420, firstApplication(application).styling().height().customPx());
    assertFalse(firstApplication(application("43", null, null)).styling().height().enabled());
  }

  @Test
  public void gradientBackgroundsAreReadBack() {
    BackgroundBlock linear = background("linear-gradient(to right, #FF0000FF 0%, #FF0000FF 30%, #0000FFFF 100%)");
    assertEquals(BackgroundMode.LINEAR, linear.mode());
    assertEquals("to_right", linear.direction());
    assertEquals("#FF0000FF", linear.from());
    assertEquals("#0000FFFF", linear.to());
    assertEquals(30, linear.ratio());
    assertNull(linear.color());

    BackgroundBlock vertical = background("linear-gradient(#FF0000FF 0%, #FF0000FF 50%, #0000FFFF 100%)");
    assertEquals("to_bottom", vertical.direction());

    BackgroundBlock radial = background("radial-gradient(#AAAAAAFF 0%, #AAAAAAFF 50%, #BBBBBBFF 100%)");
    assertEquals(BackgroundMode.RADIAL, radial.mode());
    assertNull(radial.direction());

    BackgroundBlock angular = background("conic-gradient(from 90deg at top left, #AAAAAAFF 0deg, #AAAAAAFF 22.50deg, #BBBBBBFF 90deg)");
    assertEquals(BackgroundMode.ANGULAR, angular.mode());
    assertEquals("top_left", angular.direction());
    assertEquals("#AAAAAAFF", angular.from());
    assertEquals("#BBBBBBFF", angular.to());
    assertEquals(25, angular.ratio());

    BackgroundBlock reversed = background("conic-gradient(from 180deg at top right, #BBBBBBFF 0deg, #AAAAAAFF 67.50deg, #AAAAAAFF 90deg)");
    assertEquals(BackgroundMode.ANGULAR, reversed.mode());
    assertEquals("top_right", reversed.direction());
    assertEquals("#AAAAAAFF", reversed.from());
    assertEquals("#BBBBBBFF", reversed.to());
    assertEquals(25, reversed.ratio());

    BackgroundBlock bottomLeft = background("conic-gradient(from 0deg at bottom left, #BBBBBBFF 0deg, #AAAAAAFF 45.00deg, #AAAAAAFF 90deg)");
    assertEquals("bottom_left", bottomLeft.direction());
    assertEquals("#AAAAAAFF", bottomLeft.from());
    assertEquals(50, bottomLeft.ratio());

    BackgroundBlock malformedConic = background("conic-gradient(from 0deg at bottom left, #BBBBBBFF 0%, #AAAAAAFF 100%)");
    assertNull(malformedConic.mode());
    assertEquals("conic-gradient(from 0deg at bottom left, #BBBBBBFF 0%, #AAAAAAFF 100%)", malformedConic.effect());

    BackgroundBlock unknown = background("url(/image.png)");
    assertTrue(unknown.enabled());
    assertNull(unknown.mode());
    assertEquals("url(/image.png)", unknown.effect());
  }

  @Test
  public void imageBackgroundReadsItsUrlAndTokens() {
    ModelStyle style = new ModelStyle();
    style.setBackgroundImage("/portal/rest/v1/social/attachments/containerBackground/page_1_42/9");
    style.setBackgroundSize("cover");
    style.setBackgroundRepeat("no-repeat");
    Application application = application("42", "layout-bg-margin-top-10 layout-bg-radius-tl-4 layout-bg-radius-tr-4", style);

    BackgroundBlock background = firstApplication(application).styling().background();

    assertTrue(background.enabled());
    assertEquals(BackgroundMode.SOLID, background.mode());
    assertEquals("/portal/rest/v1/social/attachments/containerBackground/page_1_42/9", background.image().url());
    assertEquals("cover", background.image().size());
    assertEquals("no-repeat", background.image().repeat());
    assertEquals(10, background.image().margins().top());
    assertNull(background.image().margins().left());
    assertEquals(4, background.image().corners().topLeft());
    assertNull(background.image().corners().bottomLeft());
  }

  @Test
  public void filterDropsWhatTheUserCannotAccess() {
    Application visible = application("1", null, null);
    Application hidden = application("2", null, null);
    hidden.setAccessPermissions(new String[] { "*:/platform/administrators" });
    when(aclService.hasAccessPermission(hidden, USER)).thenReturn(false);
    Container section = container(LayoutDescriptionService.FLEX_TEMPLATE, FLEX_CLASS);
    Container cell = cell("flex-cell");
    children(cell, visible, hidden);
    children(section, cell);
    Container page = page(section);

    ModelObject filtered = descriptionService.filterAccessible(page, USER);

    List<ApplicationDescription> applications = descriptionService.toPageDescription(filtered, PAGE_REF, LayoutVersion.PUBLISHED)
                                                                  .sections()
                                                                  .get(0)
                                                                  .columnsContent()
                                                                  .get(0);
    assertEquals(1, applications.size());
    assertEquals("1", applications.get(0).applicationId());
    assertNull(descriptionService.filterAccessible(hidden, USER));
  }

  @Test
  public void siteLayoutIsDescribedByItsSidebars() {
    SiteDescription description = describedSite();

    assertEquals(5L, description.siteId());
    assertEquals("Test site", description.label());
    assertTrue(description.bannerPresent());
    assertTrue(description.draft());
    assertEquals(List.of("Everyone"), description.accessPermissions());
    assertEquals(Boolean.TRUE, description.leftSidebar().options().fullHeight());
    assertEquals(310, description.leftSidebar().options().width());
    assertEquals(DisplayMode.HIDE_MOBILE, description.leftSidebar().options().display());
    assertFalse(description.leftSidebar().options().sticky());
    assertNotNull(description.leftSidebar().containerId());
    assertEquals(1, description.leftSidebar().applications().size());
    assertEquals(Boolean.FALSE, description.rightSidebar().options().fullHeight());
    assertEquals(250, description.rightSidebar().options().width());
    assertTrue(description.rightSidebar().options().sticky());
  }

  @Test
  public void siteLayoutIsDescribedByItsBanners() {
    SiteDescription description = describedSite();

    assertEquals(1, description.topbars().size());
    assertEquals(60, description.topbars().get(0).options().height());
    assertTrue(description.topbars().get(0).options().sticky());
    assertEquals(DisplayMode.BOTH, description.topbars().get(0).options().display());
    assertNull(description.topbars().get(0).applications());
    assertEquals(2, description.topbars().get(0).columns().size());
    assertEquals(List.of("2"), description.topbars().get(0).columns().get(0).applications().stream().map(ApplicationDescription::applicationId).toList());
    assertNotNull(description.topbars().get(0).columns().get(0).columnId());
    assertEquals(180, description.topbars().get(0).columns().get(0).width());
    assertTrue(description.topbars().get(0).columns().get(1).applications().isEmpty());
    assertNull(description.topbars().get(0).columns().get(1).width());
    assertEquals("#111111", description.topbars().get(0).styling().background().color());
    assertEquals("#222222", description.topbars().get(0).styling().background().scrollColor());
    assertNull(description.topbars().get(0).styling().border());
    assertNotNull(description.topbars().get(0).styling().text());
    assertEquals(1, description.bottomBars().size());
    assertEquals(DisplayMode.HIDE_MOBILE, description.bottomBars().get(0).options().display());
    assertTrue(description.bottomBars().get(0).columns().isEmpty());
  }

  private SiteDescription describedSite() {
    return descriptionService.toSiteDescription(describedPortalSite(), storedSiteLayout(), "Test site", "A site", true);
  }

  private PortalConfig describedPortalSite() {
    PortalConfig site = new PortalConfig("portal", "test", "portal_5");
    site.setAccessPermissions(new String[] { "Everyone" });
    site.setEditPermission("*:/platform/administrators");
    site.setBannerFileId(3L);
    site.setDisplayed(true);
    return site;
  }

  private Container storedSiteLayout() {
    Container outerLeftCell = container(LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, "hidden-sm-and-down");
    outerLeftCell.setWidth("310");
    children(outerLeftCell, application("1", null, null));
    Container outerLeft = container(LayoutDescriptionService.SIDEBAR_TEMPLATE, null);
    children(outerLeft, outerLeftCell);
    Container outerRight = container(LayoutDescriptionService.SIDEBAR_TEMPLATE, null);

    Container topCell = container(LayoutDescriptionService.BANNER_CELL_TEMPLATE, null);
    topCell.setWidth("180");
    children(topCell, application("2", null, null));
    Container top = container(LayoutDescriptionService.BANNER_TEMPLATE, "layout-banner-top-section layout-sticky-section");
    top.setHeight("60");
    ModelStyle topStyle = new ModelStyle();
    topStyle.setBackgroundColor("#111111@#222222");
    top.setCssStyle(topStyle);
    children(top, topCell, container(LayoutDescriptionService.BANNER_CELL_TEMPLATE, null));
    Container bottom = container(LayoutDescriptionService.BANNER_TEMPLATE, "layout-banner-bottom-section hidden-sm-and-down");

    Container innerRightCell = container(LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, null);
    innerRightCell.setWidth("250px");
    Container innerRight = container(LayoutDescriptionService.SIDEBAR_TEMPLATE, "layout-sticky-section");
    children(innerRight, innerRightCell);
    Container center = container(LayoutDescriptionService.SITE_MIDDLE_CENTER_TEMPLATE, null);
    children(center, container(LayoutDescriptionService.SIDEBAR_TEMPLATE, null), new PageBody(), innerRight);
    Container middle = container(LayoutDescriptionService.SITE_MIDDLE_TEMPLATE, null);
    children(middle, top, center, bottom);
    Container root = container("system:/groovy/portal/webui/container/UISiteLayout.gtmpl", null);
    children(root, outerLeft, middle, outerRight);
    return root;
  }

  @Test
  public void siteLayoutIsRebuiltInTheEditorsShape() throws Exception {
    PortalConfig site = storedSite();
    Container stored = site.getPortalLayout();
    Container outerLeftCell = findContainer(stored, LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, 0);
    Container topBanner = findContainer(stored, LayoutDescriptionService.BANNER_TEMPLATE, 0);
    instance(10L, "content/NewsListView", "News");
    SiteContainerDescription left = new SiteContainerDescription(outerLeftCell.getStorageId(),
                                                                 new SiteContainerOptions(null, 250, true, DisplayMode.HIDE_MOBILE, null),
                                                                 null,
                                                                 List.of(new ApplicationDescription("1", null, null, "Menu", null, null, null, false, null)));
    String firstColumnId = ((Container) topBanner.getChildren().get(0)).getStorageId();
    String secondColumnId = ((Container) topBanner.getChildren().get(1)).getStorageId();
    SiteContainerDescription top = banner(topBanner.getStorageId(),
                                          new SiteContainerOptions(60, null, false, null, null),
                                          null,
                                          column(firstColumnId, 200, new ApplicationDescription("2", null, null, null, null, null, null, false, null)),
                                          column(secondColumnId, null, new ApplicationDescription(null, null, 10L, null, null, DisplayMode.HIDE_DESKTOP, null, false, null)),
                                          column(null, null));
    SiteContainerDescription bottom = banner(null, null, null, column(null, null));

    LayoutModel result = descriptionService.toSiteLayout(new SiteLayoutUpdate(left, null, List.of(top), List.of(bottom)), site, false, USER, Locale.ENGLISH);

    List<LayoutModel> rootChildren = result.getChildren();
    assertEquals(3, rootChildren.size());
    LayoutModel outerLeft = rootChildren.get(0);
    assertEquals(LayoutDescriptionService.SIDEBAR_TEMPLATE, outerLeft.getTemplate());
    assertEquals("layout-sticky-section", outerLeft.getCssClass());
    LayoutModel cell = outerLeft.getChildren().get(0);
    assertEquals(outerLeftCell.getStorageId(), cell.getStorageId());
    assertEquals("250", cell.getWidth());
    assertEquals("hidden-sm-and-down", cell.getCssClass());
    assertEquals(1, cell.getChildren().size());
    assertEquals("1", cell.getChildren().get(0).getStorageId());
    assertEquals("Menu", cell.getChildren().get(0).getTitle());
    LayoutModel outerRight = rootChildren.get(2);
    assertEquals(LayoutDescriptionService.SIDEBAR_TEMPLATE, outerRight.getTemplate());
    assertTrue(outerRight.getChildren().isEmpty());
    assertNull(outerRight.getCssClass());

    LayoutModel middle = rootChildren.get(1);
    assertEquals(3, middle.getChildren().size());
    LayoutModel writtenTop = middle.getChildren().get(0);
    assertEquals(topBanner.getStorageId(), writtenTop.getStorageId());
    assertEquals("60", writtenTop.getHeight());
    assertEquals("layout-banner-top-section", writtenTop.getCssClass());
    assertEquals(3, writtenTop.getChildren().size());
    LayoutModel firstColumn = writtenTop.getChildren().get(0);
    assertEquals(firstColumnId, firstColumn.getStorageId());
    assertEquals("200", firstColumn.getWidth());
    assertEquals(List.of("2"), firstColumn.getChildren().stream().map(LayoutModel::getStorageId).toList());
    LayoutModel secondColumn = writtenTop.getChildren().get(1);
    assertEquals(secondColumnId, secondColumn.getStorageId());
    assertNull(secondColumn.getWidth());
    assertEquals(1, secondColumn.getChildren().size());
    assertNull(secondColumn.getChildren().get(0).getStorageId());
    assertEquals("content/NewsListView", secondColumn.getChildren().get(0).getContentId());
    assertEquals("News", secondColumn.getChildren().get(0).getTitle());
    assertEquals("hidden-md-and-up", secondColumn.getChildren().get(0).getCssClass());
    LayoutModel thirdColumn = writtenTop.getChildren().get(2);
    assertNull(thirdColumn.getStorageId());
    assertEquals(LayoutDescriptionService.BANNER_CELL_TEMPLATE, thirdColumn.getTemplate());
    assertTrue(thirdColumn.getChildren().isEmpty());
    LayoutModel center = middle.getChildren().get(1);
    assertEquals(LayoutDescriptionService.SITE_MIDDLE_CENTER_TEMPLATE, center.getTemplate());
    assertEquals(3, center.getChildren().size());
    assertTrue(center.getChildren().get(0).getChildren().isEmpty());
    assertEquals(EntityMapper.PAGE_BODY_TEMPLATE, center.getChildren().get(1).getTemplate());
    assertTrue(center.getChildren().get(2).getChildren().isEmpty());
    LayoutModel writtenBottom = middle.getChildren().get(2);
    assertNull(writtenBottom.getStorageId());
    assertEquals("layout-banner-bottom-section", writtenBottom.getCssClass());
    assertEquals("57", writtenBottom.getHeight());
    assertEquals(1, writtenBottom.getChildren().size());
    assertEquals(LayoutDescriptionService.BANNER_CELL_TEMPLATE, writtenBottom.getChildren().get(0).getTemplate());

    Container saved = result.toSite().getPortalLayout();
    Application kept = (Application) ((Container) ((Container) saved.getChildren().get(0)).getChildren().get(0)).getChildren().get(0);
    assertTrue(kept.getState() instanceof PersistentApplicationState);
  }

  @Test
  public void aSidebarApplicationKeepsTheHeightTheSiteEditorGaveIt() throws Exception {
    PortalConfig site = storedSite();
    Container outerLeftCell = findContainer(site.getPortalLayout(), LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, 0);
    ((Application) outerLeftCell.getChildren().get(0)).setHeight("300px");
    SiteContainerDescription left = new SiteContainerDescription(outerLeftCell.getStorageId(),
                                                                 null,
                                                                 null,
                                                                 List.of(new ApplicationDescription("1", null, null, null, null, null, null, false, null)));

    LayoutModel result = descriptionService.toSiteLayout(new SiteLayoutUpdate(left, null, null, null), site, false, USER, Locale.ENGLISH);

    assertEquals("300px", result.getChildren().get(0).getChildren().get(0).getChildren().get(0).getHeight());
  }

  @Test
  public void innerSidebarsSitBetweenTheBanners() throws Exception {
    PortalConfig site = storedSite();
    SiteContainerDescription right = new SiteContainerDescription(null, new SiteContainerOptions(null, null, false, null, false), null, null);

    LayoutModel result = descriptionService.toSiteLayout(new SiteLayoutUpdate(null, right, null, null), site, false, USER, Locale.ENGLISH);

    assertTrue(result.getChildren().get(0).getChildren().isEmpty());
    assertTrue(result.getChildren().get(2).getChildren().isEmpty());
    LayoutModel middle = result.getChildren().get(1);
    assertEquals(1, middle.getChildren().size());
    LayoutModel innerRight = middle.getChildren().get(0).getChildren().get(2);
    assertEquals(1, innerRight.getChildren().size());
    assertEquals("310", innerRight.getChildren().get(0).getWidth());
    assertNull(innerRight.getChildren().get(0).getStorageId());
  }

  @Test
  public void keptWindowsBecomeCopiesWithTheirPreferencesWhenTheDraftIsBuiltFromTheLiveLayout() throws Exception {
    PortalConfig site = storedSite();
    Container outerLeftCell = findContainer(site.getPortalLayout(), LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, 0);
    doAnswer(invocation -> {
      Application application = invocation.getArgument(0);
      TransientApplicationState state = new TransientApplicationState("social/Menu");
      Portlet portlet = new Portlet();
      portlet.setValue("key", "value");
      state.setContentState(portlet);
      application.setState(state);
      return null;
    }).when(portletInstanceService).expandPortletPreferences(any(), any());
    SiteContainerDescription left = new SiteContainerDescription(outerLeftCell.getStorageId(),
                                                                 null,
                                                                 null,
                                                                 List.of(new ApplicationDescription("1", null, null, null, null, null, null, false, null)));

    LayoutModel result = descriptionService.toSiteLayout(new SiteLayoutUpdate(left, null, null, null), site, true, USER, Locale.ENGLISH);

    assertCopiedForADraft();
    LayoutModel cell = result.getChildren().get(0).getChildren().get(0);
    assertNull(cell.getStorageId());
    LayoutModel window = cell.getChildren().get(0);
    assertNull(window.getStorageId());
    assertEquals("social/Menu", window.getContentId());
    assertEquals("value", window.getPreferences().get(0).getValue());
    Container saved = result.toSite().getPortalLayout();
    Application copy = (Application) ((Container) ((Container) saved.getChildren().get(0)).getChildren().get(0)).getChildren().get(0);
    assertTrue(copy.getState() instanceof TransientApplicationState);
    assertEquals("social/Menu", ((TransientApplicationState) copy.getState()).getContentId());
  }

  @Test
  public void hiddenElementsStayInPlaceOrRefuseTheCall() throws Exception {
    PortalConfig site = storedSite();
    Container topBanner = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 0);
    Application hidden = (Application) ((Container) topBanner.getChildren().get(0)).getChildren().get(0);
    when(aclService.hasAccessPermission(hidden, USER)).thenReturn(false);
    instance(10L, "content/NewsListView", "News");
    String firstColumnId = ((Container) topBanner.getChildren().get(0)).getStorageId();
    String secondColumnId = ((Container) topBanner.getChildren().get(1)).getStorageId();
    SiteContainerDescription keptTop = banner(topBanner.getStorageId(),
                                              null,
                                              null,
                                              column(firstColumnId, null),
                                              column(secondColumnId, null, new ApplicationDescription(null, null, 10L, null, null, null, null, false, null)));

    LayoutModel result = descriptionService.toSiteLayout(new SiteLayoutUpdate(null, null, List.of(keptTop), null), site, false, USER, Locale.ENGLISH);
    List<LayoutModel> writtenColumns = result.getChildren().get(1).getChildren().get(0).getChildren();
    assertEquals(List.of("2"), writtenColumns.get(0).getChildren().stream().map(LayoutModel::getStorageId).toList());
    assertEquals("content/NewsListView", writtenColumns.get(1).getChildren().get(0).getContentId());

    SiteContainerDescription hiddenColumnLeftOut = banner(topBanner.getStorageId(), null, null, column(secondColumnId, null));
    assertEquals(SiteLayoutAssembler.SITE_LAYOUT_HIDDEN,
                 assertThrows(IllegalAccessException.class,
                              () -> descriptionService.toSiteLayout(new SiteLayoutUpdate(null, null, List.of(hiddenColumnLeftOut), null), site, false, USER, Locale.ENGLISH)).getMessage());

    assertEquals(SiteLayoutAssembler.SITE_LAYOUT_HIDDEN,
                 assertThrows(IllegalAccessException.class,
                              () -> descriptionService.toSiteLayout(new SiteLayoutUpdate(null, null, null, null), site, false, USER, Locale.ENGLISH)).getMessage());
    SiteContainerDescription newTop = banner(null, null, null, column(null, null));
    assertEquals(SiteLayoutAssembler.SITE_LAYOUT_HIDDEN,
                 assertThrows(IllegalAccessException.class,
                              () -> descriptionService.toSiteLayout(new SiteLayoutUpdate(null, null, List.of(newTop), null), site, false, USER, Locale.ENGLISH)).getMessage());

    SiteContainerDescription movedHidden = banner(topBanner.getStorageId(),
                                                  null,
                                                  null,
                                                  column(firstColumnId, null),
                                                  column(secondColumnId, null, new ApplicationDescription("2", null, null, null, null, null, null, null, null)));
    assertEquals(SiteLayoutAssembler.APPLICATION_NOT_FOUND,
                 assertThrows(ObjectNotFoundException.class,
                              () -> descriptionService.toSiteLayout(new SiteLayoutUpdate(null, null, List.of(movedHidden), null), site, false, USER, Locale.ENGLISH)).getMessage());

    PortalConfig siteWithHiddenContainer = storedSite();
    Container hiddenCell = findContainer(siteWithHiddenContainer.getPortalLayout(), LayoutDescriptionService.BANNER_CELL_TEMPLATE, 1);
    when(aclService.hasAccessPermission(hiddenCell, USER)).thenReturn(false);
    assertEquals(SiteLayoutAssembler.SITE_LAYOUT_HIDDEN,
                 assertThrows(IllegalAccessException.class,
                              () -> descriptionService.toSiteLayout(new SiteLayoutUpdate(null, null, List.of(keptTop), null), siteWithHiddenContainer, false, USER, Locale.ENGLISH)).getMessage());
  }

  @Test
  public void aKeptContainerKeepsWhatTheCallLeavesNull() throws Exception {
    PortalConfig site = storedSite();
    Container topBanner = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 0);
    topBanner.setHeight("auto");
    topBanner.setCssClass("layout-banner-top-section layout-sticky-section hidden-sm-and-down");
    ModelStyle style = new ModelStyle();
    style.setBackgroundColor("#111111@#222222");
    style.setTextTitleColor("#333333");
    topBanner.setCssStyle(style);
    Container outerLeftCell = findContainer(site.getPortalLayout(), LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, 0);
    Container outerLeft = findContainer(site.getPortalLayout(), LayoutDescriptionService.SIDEBAR_TEMPLATE, 0);
    outerLeft.setCssClass("layout-sticky-section");
    outerLeftCell.setWidth("250");
    Application kept = (Application) outerLeftCell.getChildren().get(0);
    ModelStyle applicationStyle = new ModelStyle();
    applicationStyle.setBorderColor("#444444");
    kept.setCssStyle(applicationStyle);
    kept.setCssClass("hidden-md-and-up");
    SiteContainerDescription top = banner(topBanner.getStorageId(), null, null, storedColumns(topBanner));
    SiteContainerDescription left = new SiteContainerDescription(outerLeftCell.getStorageId(),
                                                                 null,
                                                                 null,
                                                                 List.of(new ApplicationDescription("1", null, null, null, null, null, null, null, null)));

    LayoutModel result = build(site, left, List.of(top), null);

    LayoutModel writtenTop = result.getChildren().get(1).getChildren().get(0);
    assertEquals("auto", writtenTop.getHeight());
    assertEquals(Set.of("layout-banner-top-section", "layout-sticky-section", "hidden-sm-and-down"), Set.of(writtenTop.getCssClass().split(" ")));
    assertEquals("#111111@#222222", writtenTop.getBackgroundColor());
    assertEquals("#333333", writtenTop.getTextTitleColor());
    LayoutModel writtenLeft = result.getChildren().get(0);
    assertEquals("layout-sticky-section", writtenLeft.getCssClass());
    assertEquals("250", writtenLeft.getChildren().get(0).getWidth());
    LayoutModel writtenApplication = writtenLeft.getChildren().get(0).getChildren().get(0);
    assertEquals("#444444", writtenApplication.getBorderColor());
    assertEquals("hidden-md-and-up", writtenApplication.getCssClass());

    SiteContainerDescription unstuck = banner(topBanner.getStorageId(), new SiteContainerOptions(null, null, false, DisplayMode.BOTH, null), null, storedColumns(topBanner));
    result = build(site, null, List.of(unstuck), null);
    writtenTop = result.getChildren().get(1).getChildren().get(0);
    assertEquals("layout-banner-top-section", writtenTop.getCssClass());
    assertEquals("#111111", writtenTop.getBackgroundColor());

    style.setBackgroundImage("/portal/rest/v1/social/attachments/containerBackground/site_5_1/7");
    style.setBackgroundSize("cover");
    topBanner.setCssClass("layout-banner-top-section layout-bg-margin-top-4");
    SiteContainerDescription recoloured = banner(topBanner.getStorageId(),
                                                 null,
                                                 new StylingDescription(null, null, null, new BackgroundBlock(true, null, "#777777", null, null, null, null, null, null, null), null, null),
                                                 storedColumns(topBanner));
    result = build(site, null, List.of(recoloured), null);
    writtenTop = result.getChildren().get(1).getChildren().get(0);
    assertEquals("#777777", writtenTop.getBackgroundColor());
    assertEquals("/portal/rest/v1/social/attachments/containerBackground/site_5_1/7", writtenTop.getBackgroundImage());
    assertEquals("cover", writtenTop.getBackgroundSize());
    assertEquals(Set.of("layout-banner-top-section", "layout-bg-margin-top-4"), Set.of(writtenTop.getCssClass().split(" ")));
    assertEquals("#333333", writtenTop.getTextTitleColor());
  }

  @Test
  public void aKeptElementTheCallDoesNotStyleIsNeitherRewrittenNorRevalidated() throws Exception {
    PortalConfig site = storedSite();
    Container outerLeftCell = findContainer(site.getPortalLayout(), LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, 0);
    Application kept = (Application) outerLeftCell.getChildren().get(0);
    ModelStyle style = new ModelStyle();
    style.setBackgroundImage("/portal/rest/v1/social/attachments/containerBackground/site_5_1/7");
    style.setMarginTop(99);
    style.setTextTitleBackgroundPadding("8px 8px 8px 8px");
    kept.setCssStyle(style);
    SiteContainerDescription left = new SiteContainerDescription(outerLeftCell.getStorageId(),
                                                                 null,
                                                                 null,
                                                                 List.of(new ApplicationDescription("1", null, null, null, null, null, null, null, null)));

    LayoutModel written = build(site, left, null, null).getChildren().get(0).getChildren().get(0).getChildren().get(0);

    assertNull(written.getBackgroundColor());
    assertEquals("/portal/rest/v1/social/attachments/containerBackground/site_5_1/7", written.getBackgroundImage());
    assertEquals(99, written.getMarginTop());
    assertEquals("8px 8px 8px 8px", written.getTextTitleBackgroundPadding());
  }

  @Test
  public void aKeptInnerSidebarStaysInItsSlot() throws Exception {
    PortalConfig site = storedSite();
    Container innerRightCell = findContainer(site.getPortalLayout(), LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, 1);
    SiteContainerDescription right = new SiteContainerDescription(innerRightCell.getStorageId(), null, null, null);

    LayoutModel result = build(site, null, null, null, right);

    assertTrue(result.getChildren().get(2).getChildren().isEmpty());
    LayoutModel innerRight = result.getChildren().get(1).getChildren().get(0).getChildren().get(2);
    assertEquals(innerRightCell.getStorageId(), innerRight.getChildren().get(0).getStorageId());
  }

  @Test
  public void aStickySidebarMovedBetweenTheSlotsStaysSticky() throws Exception {
    PortalConfig site = storedSite();
    Container outerLeftCell = findContainer(site.getPortalLayout(), LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, 0);
    findContainer(site.getPortalLayout(), LayoutDescriptionService.SIDEBAR_TEMPLATE, 0).setCssClass("layout-sticky-section");
    SiteContainerDescription movedInner = new SiteContainerDescription(outerLeftCell.getStorageId(),
                                                                       new SiteContainerOptions(null, null, null, null, false),
                                                                       null,
                                                                       List.of(new ApplicationDescription("1", null, null, null, null, null, null, null, null)));

    LayoutModel result = build(site, movedInner, null, null);

    assertTrue(result.getChildren().get(0).getChildren().isEmpty());
    assertNull(result.getChildren().get(0).getCssClass());
    LayoutModel innerLeft = result.getChildren().get(1).getChildren().get(0).getChildren().get(0);
    assertEquals("layout-sticky-section", innerLeft.getCssClass());
    assertEquals(outerLeftCell.getStorageId(), innerLeft.getChildren().get(0).getStorageId());
  }

  @Test
  public void aBlockSentWithoutItsFlagIsOn() throws Exception {
    PortalConfig site = storedSite();
    Container topBanner = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 0);
    ModelStyle style = new ModelStyle();
    style.setBackgroundColor("#111111");
    style.setBackgroundImage("/portal/rest/v1/social/attachments/containerBackground/site_5_1/7");
    topBanner.setCssStyle(style);
    SiteContainerDescription recoloured = banner(topBanner.getStorageId(),
                                                 null,
                                                 new StylingDescription(null, null, null, new BackgroundBlock(null, null, "#777777", null, null, null, null, null, null, null), null, null),
                                                 storedColumns(topBanner));

    LayoutModel writtenTop = build(site, null, List.of(recoloured), null).getChildren().get(1).getChildren().get(0);

    assertEquals("#777777", writtenTop.getBackgroundColor());
    assertEquals("/portal/rest/v1/social/attachments/containerBackground/site_5_1/7", writtenTop.getBackgroundImage());
  }

  @Test
  public void onlyATopbarCanBeSticky() throws Exception {
    PortalConfig site = storedSite();
    SiteContainerDescription stickyBar = banner(null, new SiteContainerOptions(null, null, true, null, null), null, column(null, null));
    assertEquals(SiteLayoutAssembler.STICKY_NOT_ACCEPTED, refused(() -> build(site, null, null, List.of(stickyBar))));

    LayoutModel topbar = build(site, null, List.of(stickyBar), null).getChildren().get(1).getChildren().get(0);
    assertEquals(Set.of("layout-banner-top-section", "layout-sticky-section"), Set.of(topbar.getCssClass().split(" ")));

    Container bottom = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 1);
    bottom.setCssClass("layout-banner-bottom-section layout-sticky-section");
    ModelStyle style = new ModelStyle();
    style.setBackgroundColor("#111111@#222222");
    bottom.setCssStyle(style);
    SiteContainerDescription echoed = banner(bottom.getStorageId(),
                                             new SiteContainerOptions(null, null, true, null, null),
                                             new StylingDescription(null, null, null, new BackgroundBlock(true, null, "#111111", null, null, null, null, "#222222", null, null), null, null),
                                             column(null, null));
    LayoutModel written = build(site, null, null, List.of(echoed)).getChildren().get(1).getChildren().get(1);
    assertEquals("layout-banner-bottom-section", written.getCssClass());
    assertEquals("#111111", written.getBackgroundColor());
    SiteContainerDescription untouched = banner(bottom.getStorageId(), null, null, column(null, null));
    written = build(site, null, null, List.of(untouched)).getChildren().get(1).getChildren().get(1);
    assertEquals("layout-banner-bottom-section", written.getCssClass());
    assertEquals("#111111", written.getBackgroundColor());
    SiteContainerDescription scrolled = banner(bottom.getStorageId(),
                                               null,
                                               new StylingDescription(null, null, null, new BackgroundBlock(true, null, "#111111", null, null, null, null, "#333333", null, null), null, null),
                                               column(null, null));
    assertEquals(LayoutStylingService.REFUSAL_PREFIX + "background.scroll_color", refused(() -> build(site, null, null, List.of(scrolled))));
  }

  @Test
  public void columnsOfATopbarOrABottomBarAreCheckedBeforeAnyWrite() throws Exception {
    PortalConfig site = storedSite();
    instance(10L, "content/NewsListView", "News");
    Container topBanner = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 0);
    Container bottomBanner = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 1);
    children(bottomBanner, container(LayoutDescriptionService.BANNER_CELL_TEMPLATE, null));
    String topColumnId = ((Container) topBanner.getChildren().get(0)).getStorageId();
    String bottomColumnId = ((Container) bottomBanner.getChildren().get(0)).getStorageId();
    String sidebarCellId = findContainer(site.getPortalLayout(), LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, 0).getStorageId();
    ApplicationDescription news = new ApplicationDescription(null, null, 10L, null, null, null, null, false, null);

    SiteContainerDescription flat = new SiteContainerDescription(null, null, null, List.of(news));
    assertEquals(SiteLayoutAssembler.APPLICATIONS_NOT_ACCEPTED, refused(() -> build(site, null, List.of(flat), null)));
    SiteContainerDescription noColumns = new SiteContainerDescription(null, null, null, null, null);
    assertEquals(SiteLayoutAssembler.COLUMNS_NOT_ACCEPTED, refused(() -> build(site, null, List.of(noColumns), null)));
    assertEquals(SiteLayoutAssembler.COLUMNS_NOT_ACCEPTED, refused(() -> build(site, null, null, List.of(banner(null, null, null)))));
    SiteColumnDescription[] sixtyFive = java.util.Collections.nCopies(65, column(null, null)).toArray(SiteColumnDescription[]::new);
    assertEquals(SiteLayoutAssembler.COLUMNS_NOT_ACCEPTED, refused(() -> build(site, null, List.of(banner(null, null, null, sixtyFive)), null)));
    SiteContainerDescription nullColumn = new SiteContainerDescription(null, null, null, null, java.util.Arrays.asList(column(null, null), null));
    assertEquals(SiteLayoutAssembler.COLUMNS_NOT_ACCEPTED, refused(() -> build(site, null, List.of(nullColumn), null)));

    assertEquals(SiteLayoutAssembler.COLUMN_WIDTH_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(null, null, null, column(null, 200), column(null, 200))), null)));
    assertEquals(SiteLayoutAssembler.COLUMN_WIDTH_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(null, null, null, column(null, 200))), null)));
    assertEquals(SiteLayoutAssembler.COLUMN_WIDTH_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(null, null, null, column(null, 49), column(null, null))), null)));
    assertEquals(SiteLayoutAssembler.COLUMN_WIDTH_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(null, null, null, column(null, 1001), column(null, null))), null)));
    assertEquals(SiteLayoutAssembler.COLUMN_APPLICATIONS_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(null, null, null, column(null, null, news, news))), null)));

    assertEquals(SiteLayoutAssembler.COLUMN_NOT_FOUND,
                 assertThrows(ObjectNotFoundException.class,
                              () -> build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column("nope", null))), null)).getMessage());
    assertEquals(SiteLayoutAssembler.COLUMN_ID_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(bottomColumnId, null))), null)));
    assertEquals(SiteLayoutAssembler.COLUMN_ID_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(null, null, null, column(topColumnId, null))), null)));
    assertEquals(SiteLayoutAssembler.COLUMN_ID_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(sidebarCellId, null))), null)));
    assertEquals(SiteLayoutAssembler.COLUMN_ID_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(topColumnId, null), column(topColumnId, null))), null)));
    verify(portletInstanceService, never()).getPortletInstance(anyLong(), any(), any(), anyBoolean());

    SiteColumnDescription[] sixtyFour = java.util.Collections.nCopies(64, column(null, null)).toArray(SiteColumnDescription[]::new);
    LayoutModel widest = build(site, null, List.of(banner(null, null, null, sixtyFour)), null).getChildren().get(1).getChildren().get(0);
    assertEquals(64, widest.getChildren().size());
    LayoutModel bounds = build(site, null, List.of(banner(null, null, null, column(null, 50), column(null, 1000), column(null, null))), null)
                                                                                                                                     .getChildren()
                                                                                                                                     .get(1)
                                                                                                                                     .getChildren()
                                                                                                                                     .get(0);
    assertEquals(List.of("50", "1000"), bounds.getChildren().subList(0, 2).stream().map(LayoutModel::getWidth).toList());
  }

  @Test
  public void keptColumnsAreWrittenInTheOrderGivenAndALeftOutColumnIsRemoved() throws Exception {
    PortalConfig site = storedSite();
    Container topBanner = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 0);
    Container firstColumn = (Container) topBanner.getChildren().get(0);
    Container secondColumn = (Container) topBanner.getChildren().get(1);
    firstColumn.setWidth("300");
    secondColumn.setWidth("200");
    Container thirdColumn = container(LayoutDescriptionService.BANNER_CELL_TEMPLATE, null);
    children(thirdColumn, application("6", null, null));
    children(topBanner, firstColumn, secondColumn, thirdColumn);

    firstColumn.setCssClass("hidden-sm-and-down");
    ApplicationDescription two = new ApplicationDescription("2", null, null, null, null, null, null, null, null);
    SiteContainerDescription top = banner(topBanner.getStorageId(),
                                          null,
                                          null,
                                          column(thirdColumn.getStorageId(), 120),
                                          column(firstColumn.getStorageId(), null, two));

    LayoutModel writtenTop = build(site, null, List.of(top), null).getChildren().get(1).getChildren().get(0);

    assertEquals(List.of(thirdColumn.getStorageId(), firstColumn.getStorageId()),
                 writtenTop.getChildren().stream().map(LayoutModel::getStorageId).toList());
    assertEquals("120", writtenTop.getChildren().get(0).getWidth());
    assertTrue(writtenTop.getChildren().get(0).getChildren().isEmpty());
    assertNull(writtenTop.getChildren().get(1).getWidth());
    assertEquals("hidden-sm-and-down", writtenTop.getChildren().get(1).getCssClass());
    assertEquals(List.of("2"), writtenTop.getChildren().get(1).getChildren().stream().map(LayoutModel::getStorageId).toList());

    assertEquals(SiteLayoutAssembler.COLUMN_APPLICATIONS_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(thirdColumn.getStorageId(), 120, two), column(firstColumn.getStorageId(), null))), null)));
    assertEquals(SiteLayoutAssembler.COLUMN_APPLICATIONS_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(null, null, two))), null)));
    Container outerLeftCell = findContainer(site.getPortalLayout(), LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, 0);
    SiteContainerDescription left = new SiteContainerDescription(outerLeftCell.getStorageId(), null, null, List.of(two));
    LayoutModel movedToSidebar = build(site, left, List.of(banner(topBanner.getStorageId(), null, null, column(firstColumn.getStorageId(), null))), null);
    assertEquals(List.of("2"), movedToSidebar.getChildren().get(0).getChildren().get(0).getChildren().stream().map(LayoutModel::getStorageId).toList());
    LayoutModel leftColumn = movedToSidebar.getChildren().get(1).getChildren().get(0).getChildren().get(0);
    assertEquals(firstColumn.getStorageId(), leftColumn.getStorageId());
    assertEquals("hidden-sm-and-down", leftColumn.getCssClass());
    assertTrue(leftColumn.getChildren().isEmpty());
    SiteContainerDescription emptyLeft = new SiteContainerDescription(outerLeftCell.getStorageId(), null, null, List.of());
    ApplicationDescription one = new ApplicationDescription("1", null, null, null, null, null, null, null, null);
    LayoutModel movedFromSidebar = build(site, emptyLeft, List.of(banner(topBanner.getStorageId(), null, null, column(firstColumn.getStorageId(), null, two), column(null, null, one))), null);
    assertEquals(List.of("1"), movedFromSidebar.getChildren().get(1).getChildren().get(0).getChildren().get(1).getChildren().stream().map(LayoutModel::getStorageId).toList());
  }

  @Test
  public void aColumnTakingTheWidthOfItsApplicationIsReadAndWrittenAsFitContent() throws Exception {
    PortalConfig site = storedSite();
    Container topBanner = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 0);
    Container firstColumn = (Container) topBanner.getChildren().get(0);
    Container secondColumn = (Container) topBanner.getChildren().get(1);
    firstColumn.setWidth("fit-content");

    SiteDescription read = descriptionService.toSiteDescription(describedPortalSite(), site.getPortalLayout(), "Test", null, true);
    SiteColumnDescription readColumn = read.topbars().get(0).columns().get(0);
    assertEquals(Boolean.TRUE, readColumn.fitContent());
    assertNull(readColumn.width());
    assertNull(read.topbars().get(0).columns().get(1).fitContent());

    LayoutModel kept = build(site, null, List.of(banner(topBanner.getStorageId(), null, null, readColumn, column(secondColumn.getStorageId(), null))), null)
                                                                                                                                                         .getChildren()
                                                                                                                                                         .get(1)
                                                                                                                                                         .getChildren()
                                                                                                                                                         .get(0);
    assertEquals("fit-content", kept.getChildren().get(0).getWidth());

    LayoutModel shared = build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(firstColumn.getStorageId(), null), column(secondColumn.getStorageId(), null))), null)
                                                                                                                                                                                  .getChildren()
                                                                                                                                                                                  .get(1)
                                                                                                                                                                                  .getChildren()
                                                                                                                                                                                  .get(0);
    assertNull(shared.getChildren().get(0).getWidth());

    SiteColumnDescription lastFitting = new SiteColumnDescription(null, null, true, List.of());
    LayoutModel added = build(site, null, List.of(banner(null, null, null, column(null, 200), lastFitting)), null).getChildren().get(1).getChildren().get(0);
    assertEquals(List.of("200", "fit-content"), added.getChildren().stream().map(LayoutModel::getWidth).toList());

    SiteColumnDescription both = new SiteColumnDescription(null, 200, true, List.of());
    assertEquals(SiteLayoutAssembler.COLUMN_FIT_CONTENT_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(null, null, null, both, column(null, null))), null)));
  }

  /**
   * The site layout editor's "Align App" option writes its choice as tokens
   * on the column, center or end per axis and none for start, which the
   * shipped site templates set to center on both axes. The read answers
   * them per axis, and the write sets exactly the editor's tokens, keeps the
   * stored ones when the call says nothing, and leaves a new column at start.
   * Mutants this pins: a read answering start for every column, a write
   * ignoring the alignment, a write dropping the other axis or the column's
   * other tokens, and a new column given the templates' center.
   */
  @Test
  public void aColumnAlignmentIsReadFromTheEditorsTokensAndWrittenAsTheEditorDoes() throws Exception {
    PortalConfig site = storedSite();
    Container topBanner = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 0);
    Container centered = (Container) topBanner.getChildren().get(0);
    Container plain = (Container) topBanner.getChildren().get(1);
    centered.setCssClass("ms-5 application-align-v-center application-align-h-center");

    SiteContainerDescription read = descriptionService.toSiteDescription(describedPortalSite(), site.getPortalLayout(), "Test", null, true)
                                                      .topbars()
                                                      .get(0);
    assertEquals(Alignment.CENTER, read.columns().get(0).hAlign());
    assertEquals(Alignment.CENTER, read.columns().get(0).vAlign());
    assertEquals(Alignment.START, read.columns().get(1).hAlign());
    assertEquals(Alignment.START, read.columns().get(1).vAlign());

    SiteColumnDescription toEnd = new SiteColumnDescription(centered.getStorageId(), null, null, Alignment.END, null, List.of());
    SiteColumnDescription untouched = column(plain.getStorageId(), null);
    SiteColumnDescription added = new SiteColumnDescription(null, null, null, Alignment.CENTER, Alignment.END, List.of());
    SiteColumnDescription left = new SiteColumnDescription(null, null, null, null, null, List.of());
    List<LayoutModel> written = build(site, null, List.of(banner(topBanner.getStorageId(), null, null, toEnd, untouched, added, left)), null)
                                                                                                                                  .getChildren()
                                                                                                                                  .get(1)
                                                                                                                                  .getChildren()
                                                                                                                                  .get(0)
                                                                                                                                  .getChildren();
    assertEquals("ms-5 application-align-v-center application-align-h-end", written.get(0).getCssClass());
    assertNull(written.get(1).getCssClass());
    assertEquals("application-align-h-center application-align-v-end", written.get(2).getCssClass());
    assertNull(written.get(3).getCssClass());

    SiteColumnDescription sentBack = read.columns().get(0);
    LayoutModel roundTrip = build(site, null, List.of(banner(topBanner.getStorageId(), null, null, sentBack, read.columns().get(1))), null)
                                                                                                                         .getChildren()
                                                                                                                         .get(1)
                                                                                                                         .getChildren()
                                                                                                                         .get(0);
    assertEquals("ms-5 application-align-v-center application-align-h-center", roundTrip.getChildren().get(0).getCssClass());

    SiteColumnDescription toStart = new SiteColumnDescription(centered.getStorageId(), null, null, Alignment.START, Alignment.START, List.of());
    LayoutModel cleared = build(site, null, List.of(banner(topBanner.getStorageId(), null, null, toStart, untouched)), null)
                                                                                                                 .getChildren()
                                                                                                                 .get(1)
                                                                                                                 .getChildren()
                                                                                                                 .get(0);
    assertEquals("ms-5", cleared.getChildren().get(0).getCssClass());
  }

  @Test
  public void aColumnHoldingSeveralApplicationsIsKeptAsItIsAndTakesNoOther() throws Exception {
    PortalConfig site = storedSite();
    instance(10L, "content/NewsListView", "News");
    Container topBanner = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 0);
    Container stacked = (Container) topBanner.getChildren().get(0);
    Container empty = (Container) topBanner.getChildren().get(1);
    children(stacked, stacked.getChildren().get(0), application("7", null, null));
    ApplicationDescription two = new ApplicationDescription("2", null, null, null, null, null, null, null, null);
    ApplicationDescription seven = new ApplicationDescription("7", null, null, null, null, null, null, null, null);
    ApplicationDescription news = new ApplicationDescription(null, null, 10L, null, null, null, null, false, null);

    SiteDescription read = descriptionService.toSiteDescription(describedPortalSite(), site.getPortalLayout(), "Test", null, true);
    assertEquals(List.of("2", "7"),
                 read.topbars().get(0).columns().get(0).applications().stream().map(ApplicationDescription::applicationId).toList());

    LayoutModel writtenTop = build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(stacked.getStorageId(), null, two, seven), column(empty.getStorageId(), null))), null)
                                                                                                                                                                                  .getChildren()
                                                                                                                                                                                  .get(1)
                                                                                                                                                                                  .getChildren()
                                                                                                                                                                                  .get(0);
    assertEquals(List.of("2", "7"), writtenTop.getChildren().get(0).getChildren().stream().map(LayoutModel::getStorageId).toList());

    assertEquals(SiteLayoutAssembler.COLUMN_APPLICATIONS_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(stacked.getStorageId(), null, two, seven, news), column(empty.getStorageId(), null))), null)));
    assertEquals(SiteLayoutAssembler.COLUMN_APPLICATIONS_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(stacked.getStorageId(), null, two), column(empty.getStorageId(), null, seven, news))), null)));
    assertEquals(SiteLayoutAssembler.COLUMN_APPLICATIONS_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(empty.getStorageId(), null, two, seven))), null)));
  }

  @Test
  public void aColumnHoldingAWindowTheUserCannotSeeTakesNoOtherApplication() throws Exception {
    PortalConfig site = storedSite();
    instance(10L, "content/NewsListView", "News");
    Container topBanner = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 0);
    Container firstColumn = (Container) topBanner.getChildren().get(0);
    Container secondColumn = (Container) topBanner.getChildren().get(1);
    when(aclService.hasAccessPermission(firstColumn.getChildren().get(0), USER)).thenReturn(false);
    ApplicationDescription news = new ApplicationDescription(null, null, 10L, null, null, null, null, false, null);

    assertEquals(SiteLayoutAssembler.COLUMN_APPLICATIONS_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(firstColumn.getStorageId(), null, news), column(secondColumn.getStorageId(), null))), null)));

    LayoutModel writtenTop = build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(firstColumn.getStorageId(), null), column(secondColumn.getStorageId(), null, news))), null)
                                                                                                                                                                                              .getChildren()
                                                                                                                                                                                              .get(1)
                                                                                                                                                                                              .getChildren()
                                                                                                                                                                                              .get(0);
    assertEquals(List.of("2"), writtenTop.getChildren().get(0).getChildren().stream().map(LayoutModel::getStorageId).toList());
    assertEquals("content/NewsListView", writtenTop.getChildren().get(1).getChildren().get(0).getContentId());

    children(firstColumn, firstColumn.getChildren().get(0), application("8", null, null));
    ApplicationDescription eight = new ApplicationDescription("8", null, null, null, null, null, null, null, null);
    LayoutModel keptBeside = build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(firstColumn.getStorageId(), null, eight), column(secondColumn.getStorageId(), null))), null)
                                                                                                                                                                                             .getChildren()
                                                                                                                                                                                             .get(1)
                                                                                                                                                                                             .getChildren()
                                                                                                                                                                                             .get(0);
    assertEquals(List.of("2", "8"), keptBeside.getChildren().get(0).getChildren().stream().map(LayoutModel::getStorageId).toList());
    Container outerLeftCell = findContainer(site.getPortalLayout(), LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, 0);
    SiteContainerDescription emptyLeft = new SiteContainerDescription(outerLeftCell.getStorageId(), null, null, List.of());
    ApplicationDescription one = new ApplicationDescription("1", null, null, null, null, null, null, null, null);
    assertEquals(SiteLayoutAssembler.COLUMN_APPLICATIONS_NOT_ACCEPTED,
                 refused(() -> build(site, emptyLeft, List.of(banner(topBanner.getStorageId(), null, null, column(firstColumn.getStorageId(), null, one), column(secondColumn.getStorageId(), null))), null)));
  }

  @Test
  public void aStoredColumnWidthIsKeptWhenSentBackUnchanged() throws Exception {
    PortalConfig site = storedSite();
    Container topBanner = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 0);
    Container firstColumn = (Container) topBanner.getChildren().get(0);
    Container secondColumn = (Container) topBanner.getChildren().get(1);
    firstColumn.setWidth("1400");
    secondColumn.setWidth("30");

    SiteDescription read = descriptionService.toSiteDescription(describedPortalSite(), site.getPortalLayout(), "Test", null, true);
    assertEquals(1400, read.topbars().get(0).columns().get(0).width());
    assertEquals(30, read.topbars().get(0).columns().get(1).width());

    LayoutModel writtenTop = build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(firstColumn.getStorageId(), 1400), column(secondColumn.getStorageId(), 30))), null)
                                                                                                                                                                                       .getChildren()
                                                                                                                                                                                       .get(1)
                                                                                                                                                                                       .getChildren()
                                                                                                                                                                                       .get(0);
    assertEquals(List.of("1400", "30"), writtenTop.getChildren().stream().map(LayoutModel::getWidth).toList());

    assertEquals(SiteLayoutAssembler.COLUMN_WIDTH_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(firstColumn.getStorageId(), 1401), column(secondColumn.getStorageId(), null))), null)));
    assertEquals(SiteLayoutAssembler.COLUMN_WIDTH_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(secondColumn.getStorageId(), 1400), column(firstColumn.getStorageId(), null))), null)));
    assertEquals(SiteLayoutAssembler.COLUMN_WIDTH_NOT_ACCEPTED,
                 refused(() -> build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(firstColumn.getStorageId(), null), column(secondColumn.getStorageId(), 31))), null)));

    firstColumn.setWidth("99999999999");
    ModelStyle overflowingStyle = new ModelStyle();
    overflowingStyle.setBackgroundImage("/portal/rest/v1/social/attachments/containerBackground/site_5_1/7");
    topBanner.setCssStyle(overflowingStyle);
    ModelStyle paddedTitle = new ModelStyle();
    paddedTitle.setTextTitleBackgroundColor("#111111");
    paddedTitle.setTextTitleBackgroundPadding("99999999999px 8px 8px 8px");
    ((Application) firstColumn.getChildren().get(0)).setCssStyle(paddedTitle);
    topBanner.setCssClass("layout-banner-top-section layout-bg-margin-top-99999999999 layout-bg-margin-left-4 layout-bg-radius-tl-99999999999");
    SiteDescription overflowing = descriptionService.toSiteDescription(describedPortalSite(), site.getPortalLayout(), "Test", null, true);
    assertNull(overflowing.topbars().get(0).columns().get(0).width());
    assertNull(overflowing.topbars().get(0).styling().background().image().margins().top());
    assertEquals(4, overflowing.topbars().get(0).styling().background().image().margins().left());
    SidesBlock padding = overflowing.topbars().get(0).columns().get(0).applications().get(0).styling().text().title().background().padding();
    assertNull(padding.top());
    assertEquals(8, padding.right());
    LayoutModel cleared = build(site, null, List.of(banner(topBanner.getStorageId(), null, null, column(firstColumn.getStorageId(), null), column(secondColumn.getStorageId(), null))), null)
                                                                                                                                                                                         .getChildren()
                                                                                                                                                                                         .get(1)
                                                                                                                                                                                         .getChildren()
                                                                                                                                                                                         .get(0);
    assertNull(cleared.getChildren().get(0).getWidth());
  }

  @Test
  public void aSideHoldingTwoSidebarsIsRefused() throws Exception {
    PortalConfig site = storedSite();
    Container center = findContainer(site.getPortalLayout(), LayoutDescriptionService.SITE_MIDDLE_CENTER_TEMPLATE, 0);
    Container innerLeft = (Container) center.getChildren().get(0);
    Container innerLeftCell = container(LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, null);
    children(innerLeftCell, application("3", null, null));
    children(innerLeft, innerLeftCell);

    assertEquals(SiteLayoutAssembler.TWO_LEFT_SIDEBARS, refused(() -> build(site, null, null, null)));
    verify(portletInstanceService, never()).getPortletInstances(anyLong(), any(), any(), anyBoolean());
  }

  @Test
  public void aStoredValueTheSaveWouldRefuseIsRefusedBeforeAnyWrite() throws Exception {
    PortalConfig site = storedSite();
    Container outerLeftCell = findContainer(site.getPortalLayout(), LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, 0);
    Application kept = (Application) outerLeftCell.getChildren().get(0);
    kept.setWidth("100px; javascript:alert(1)");
    SiteContainerDescription left = new SiteContainerDescription(outerLeftCell.getStorageId(),
                                                                 null,
                                                                 null,
                                                                 List.of(new ApplicationDescription("1", null, null, null, null, null, null, null, null)));

    assertEquals(SiteLayoutAssembler.STYLING_NOT_ACCEPTED, refused(() -> build(site, left, null, null)));
  }

  @Test
  public void hiddenWindowsComeBackInTheirStoredOrder() throws Exception {
    PortalConfig site = storedSite();
    Container topBanner = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 0);
    Container firstCell = (Container) topBanner.getChildren().get(0);
    Application first = (Application) firstCell.getChildren().get(0);
    Application second = application("4", null, null);
    Application visible = application("5", null, null);
    children(firstCell, first, second, visible);
    when(aclService.hasAccessPermission(first, USER)).thenReturn(false);
    when(aclService.hasAccessPermission(second, USER)).thenReturn(false);
    SiteContainerDescription top = banner(topBanner.getStorageId(),
                                          null,
                                          null,
                                          column(firstCell.getStorageId(), null, new ApplicationDescription("5", null, null, null, null, null, null, null, null)),
                                          column(((Container) topBanner.getChildren().get(1)).getStorageId(), null));

    LayoutModel result = build(site, null, List.of(top), null);

    List<LayoutModel> written = result.getChildren().get(1).getChildren().get(0).getChildren().get(0).getChildren();
    assertEquals(List.of("2", "4", "5"), written.stream().map(LayoutModel::getStorageId).toList());
  }

  @Test
  public void aCallOfMoreThanTwoHundredElementsIsRefused() throws Exception {
    PortalConfig site = storedSite();
    SiteColumnDescription[] twenty = java.util.Collections.nCopies(20, column(null, null, new ApplicationDescription(null, null, 10L, null, null, null, null, null, null)))
                                                          .toArray(SiteColumnDescription[]::new);
    List<SiteContainerDescription> five = java.util.Collections.nCopies(5, banner(null, null, null, twenty));

    assertEquals(SiteLayoutAssembler.ELEMENTS_NOT_ACCEPTED, refused(() -> build(site, null, five, null)));
    verify(portletInstanceService, never()).getPortletInstance(anyLong(), any(), any(), anyBoolean());
  }

  @Test
  public void idsAreCheckedBeforeAnythingIsBuilt() throws Exception {
    PortalConfig site = storedSite();
    Container outerLeftCell = findContainer(site.getPortalLayout(), LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, 0);
    Container topBanner = findContainer(site.getPortalLayout(), LayoutDescriptionService.BANNER_TEMPLATE, 0);
    SiteContainerDescription unknownCell = new SiteContainerDescription("nope", null, null, null);
    assertEquals(SiteLayoutAssembler.CONTAINER_NOT_FOUND,
                 assertThrows(ObjectNotFoundException.class,
                              () -> descriptionService.toSiteLayout(new SiteLayoutUpdate(unknownCell, null, null, null), site, false, USER, Locale.ENGLISH)).getMessage());
    SiteContainerDescription bannerAsSidebar = new SiteContainerDescription(topBanner.getStorageId(), null, null, null);
    assertEquals(SiteLayoutAssembler.CONTAINER_ID_NOT_ACCEPTED,
                 refused(() -> descriptionService.toSiteLayout(new SiteLayoutUpdate(bannerAsSidebar, null, null, null), site, false, USER, Locale.ENGLISH)));
    SiteContainerDescription cell = new SiteContainerDescription(outerLeftCell.getStorageId(), null, null, null);
    assertEquals(SiteLayoutAssembler.CONTAINER_ID_NOT_ACCEPTED,
                 refused(() -> descriptionService.toSiteLayout(new SiteLayoutUpdate(cell, cell, null, null), site, false, USER, Locale.ENGLISH)));
    SiteContainerDescription unknownApplication = new SiteContainerDescription(null, null, null,
                                                                               List.of(new ApplicationDescription("nope", null, null, null, null, null, null, false, null)));
    assertEquals(SiteLayoutAssembler.APPLICATION_NOT_FOUND,
                 assertThrows(ObjectNotFoundException.class,
                              () -> descriptionService.toSiteLayout(new SiteLayoutUpdate(unknownApplication, null, null, null), site, false, USER, Locale.ENGLISH)).getMessage());
    SiteContainerDescription cellAsApplication = new SiteContainerDescription(null, null, null,
                                                                              List.of(new ApplicationDescription(outerLeftCell.getStorageId(), null, null, null, null, null, null, false, null)));
    assertEquals(SiteLayoutAssembler.APPLICATION_NOT_FOUND,
                 assertThrows(ObjectNotFoundException.class,
                              () -> descriptionService.toSiteLayout(new SiteLayoutUpdate(cellAsApplication, null, null, null), site, false, USER, Locale.ENGLISH)).getMessage());
    ApplicationDescription kept = new ApplicationDescription("1", null, null, null, null, null, null, false, null);
    SiteContainerDescription twice = new SiteContainerDescription(null, null, null, List.of(kept, kept));
    assertEquals(SiteLayoutAssembler.APPLICATION_ID_NOT_ACCEPTED,
                 refused(() -> descriptionService.toSiteLayout(new SiteLayoutUpdate(twice, null, null, null), site, false, USER, Locale.ENGLISH)));
    SiteContainerDescription nothing = new SiteContainerDescription(null, null, null,
                                                                    List.of(new ApplicationDescription(null, null, null, null, null, null, null, false, null)));
    assertEquals(SiteLayoutAssembler.APPLICATIONS_NOT_ACCEPTED,
                 refused(() -> descriptionService.toSiteLayout(new SiteLayoutUpdate(nothing, null, null, null), site, false, USER, Locale.ENGLISH)));
    verify(portletInstanceService, never()).getPortletInstance(anyLong(), any(), any(), anyBoolean());
  }

  @Test
  public void optionsAndBoundsAreChecked() throws Exception {
    PortalConfig site = storedSite();
    assertEquals(SiteLayoutAssembler.WIDTH_NOT_ACCEPTED, refused(() -> build(site, sidebar(new SiteContainerOptions(null, 49, false, null, null)), null, null)));
    assertEquals(SiteLayoutAssembler.WIDTH_NOT_ACCEPTED, refused(() -> build(site, sidebar(new SiteContainerOptions(null, 1001, false, null, null)), null, null)));
    assertEquals(SiteLayoutAssembler.HEIGHT_NOT_ACCEPTED, refused(() -> build(site, sidebar(new SiteContainerOptions(60, null, false, null, null)), null, null)));
    assertEquals(SiteLayoutAssembler.DISPLAY_NOT_ACCEPTED, refused(() -> build(site, sidebar(new SiteContainerOptions(null, null, false, DisplayMode.HIDE_DESKTOP, null)), null, null)));
    assertEquals(SiteLayoutAssembler.HEIGHT_NOT_ACCEPTED, refused(() -> build(site, null, List.of(banner(null, new SiteContainerOptions(1001, null, false, null, null), null, column(null, null))), null)));
    assertEquals(SiteLayoutAssembler.WIDTH_NOT_ACCEPTED, refused(() -> build(site, null, List.of(banner(null, new SiteContainerOptions(null, 300, false, null, null), null, column(null, null))), null)));
    assertEquals(SiteLayoutAssembler.FULL_HEIGHT_NOT_ACCEPTED, refused(() -> build(site, null, null, List.of(banner(null, new SiteContainerOptions(null, null, false, null, true), null, column(null, null))))));
    assertEquals(SiteLayoutAssembler.DISPLAY_NOT_ACCEPTED, refused(() -> build(site, null, List.of(banner(null, new SiteContainerOptions(null, null, false, DisplayMode.HIDE_DESKTOP, null), null, column(null, null))), null)));
    List<SiteContainerDescription> eleven = java.util.Collections.nCopies(11, sidebar(null));
    assertEquals(SiteLayoutAssembler.TOPBARS_NOT_ACCEPTED, refused(() -> build(site, null, eleven, null)));
    assertEquals(SiteLayoutAssembler.BOTTOM_BARS_NOT_ACCEPTED, refused(() -> build(site, null, null, eleven)));
    List<ApplicationDescription> many = java.util.Collections.nCopies(51, new ApplicationDescription(null, null, 10L, null, null, null, null, false, null));
    assertEquals(SiteLayoutAssembler.APPLICATIONS_NOT_ACCEPTED,
                 refused(() -> build(site, new SiteContainerDescription(null, null, null, many), null, null)));
    instance(10L, "content/NewsListView", "News");
    SiteContainerDescription longTitle = new SiteContainerDescription(null, null, null,
                                                                      List.of(new ApplicationDescription(null, null, 10L, "x".repeat(201), null, null, null, false, null)));
    assertEquals(SiteLayoutAssembler.TITLE_NOT_ACCEPTED, refused(() -> build(site, longTitle, null, null)));
    SiteContainerDescription withSettings = new SiteContainerDescription(null, null, null,
                                                                         List.of(new ApplicationDescription(null, null, 10L, null, null, null, Map.of("a", "b"), false, null)));
    assertEquals(SiteLayoutAssembler.APPLICATIONS_NOT_ACCEPTED, refused(() -> build(site, withSettings, null, null)));
    assertEquals(SiteLayoutAssembler.SITE_LAYOUT_NOT_EDITABLE,
                 refused(() -> build(new PortalConfig("portal", "test", "portal_5"), null, null, null)));
    PortalConfig flat = new PortalConfig("portal", "test", "portal_5");
    flat.setPortalLayout(container(LayoutDescriptionService.SITE_MIDDLE_TEMPLATE, null));
    assertEquals(SiteLayoutAssembler.SITE_LAYOUT_NOT_EDITABLE, refused(() -> build(flat, null, null, null)));
  }

  @Test
  public void anAddedApplicationComesFromTheCatalogTheUserMayPlace() throws Exception {
    PortalConfig site = storedSite();
    when(portletInstanceService.getPortletInstance(10L, USER, Locale.ENGLISH, true)).thenThrow(new IllegalAccessException());
    SiteContainerDescription byInstance = new SiteContainerDescription(null, null, null,
                                                                       List.of(new ApplicationDescription(null, null, 10L, null, null, null, null, false, null)));
    assertEquals(LayoutDescriptionService.INSTANCE_ID_NOT_ACCEPTED, refused(() -> build(site, byInstance, null, null)));
    PortletInstance disabled = instance(11L, "content/NewsListView", "News");
    disabled.setDisabled(true);
    SiteContainerDescription byDisabledInstance = new SiteContainerDescription(null, null, null,
                                                                               List.of(new ApplicationDescription(null, null, 11L, null, null, null, null, false, null)));
    assertEquals(LayoutDescriptionService.INSTANCE_ID_NOT_ACCEPTED, refused(() -> build(site, byDisabledInstance, null, null)));
    instance(12L, "content/NewsListView", "News");
    SiteContainerDescription mismatch = new SiteContainerDescription(null, null, null,
                                                                     List.of(new ApplicationDescription(null, "other/Portlet", 12L, null, null, null, null, false, null)));
    assertEquals(LayoutDescriptionService.CONTENT_ID_NOT_ACCEPTED, refused(() -> build(site, mismatch, null, null)));

    PortletInstance first = instance(13L, "social/Menu", "Menu");
    PortletInstance second = instance(14L, "social/Menu", "Other menu");
    when(portletInstanceService.getPortletInstances(0, USER, Locale.ENGLISH, true)).thenReturn(List.of(first, second));
    SiteContainerDescription byContent = new SiteContainerDescription(null, null, null,
                                                                      List.of(new ApplicationDescription(null, "social/Menu", null, null, null, null, null, false, null)));
    assertEquals(LayoutDescriptionService.CONTENT_ID_NOT_ACCEPTED, refused(() -> build(site, byContent, null, null)));
    second.setDisabled(true);
    LayoutModel result = build(site, byContent, null, null);
    LayoutModel added = result.getChildren().get(0).getChildren().get(0).getChildren().get(0);
    assertEquals("social/Menu", added.getContentId());
    assertEquals("Menu", added.getTitle());
  }

  @Test
  public void writtenSiteReadsBackThroughTheSiteDescription() throws Exception {
    PortalConfig site = storedSite();
    instance(10L, "content/NewsListView", "News");
    StylingDescription bannerStyling = new StylingDescription(new MarginsBlock(true, null, 4, null, null, null),
                                                              null,
                                                              null,
                                                              new BackgroundBlock(true, null, "#111111", null, null, null, null, "#222222", null, null),
                                                              new TextBlock(true, new TextRoleBlock("#333333", 18, true, null, null), null, null, null, null),
                                                              null);
    StylingDescription applicationStyling = new StylingDescription(new MarginsBlock(true, 24, null, null, null, null),
                                                                   new BorderBlock(true, "#444444", 2, false),
                                                                   new CornersBlock(true, 8, null, null, null, null),
                                                                   new BackgroundBlock(true, BackgroundMode.LINEAR, null, "#555555", "#666666", 30, "to_right", null, null, null),
                                                                   null,
                                                                   null);
    SiteContainerDescription top = banner(null,
                                          new SiteContainerOptions(60, null, true, DisplayMode.HIDE_MOBILE, null),
                                          bannerStyling,
                                          column(null, 240, new ApplicationDescription(null, null, 10L, null, applicationStyling, DisplayMode.HIDE_DESKTOP, null, false, null)),
                                          column(null, null));
    SiteContainerDescription left = new SiteContainerDescription(null, new SiteContainerOptions(null, 200, false, null, false), null, null);

    LayoutModel written = build(site, left, List.of(top), null);
    SiteDescription description = descriptionService.toSiteDescription(site, written.toSite().getPortalLayout(), "Test", null, true);

    assertEquals(200, description.leftSidebar().options().width());
    assertEquals(false, description.leftSidebar().options().fullHeight());
    assertNull(description.rightSidebar());
    assertEquals(1, description.topbars().size());
    SiteContainerDescription readTop = description.topbars().get(0);
    assertEquals(60, readTop.options().height());
    assertTrue(readTop.options().sticky());
    assertEquals(DisplayMode.HIDE_MOBILE, readTop.options().display());
    assertEquals(4, readTop.styling().margins().top());
    assertEquals(0, readTop.styling().margins().right());
    assertEquals("#111111", readTop.styling().background().color());
    assertEquals("#222222", readTop.styling().background().scrollColor());
    assertEquals("#333333", readTop.styling().text().title().color());
    assertEquals(18, readTop.styling().text().title().size());
    assertEquals(true, readTop.styling().text().title().bold());
    assertEquals(2, readTop.columns().size());
    assertEquals(240, readTop.columns().get(0).width());
    assertNull(readTop.columns().get(1).width());
    assertTrue(readTop.columns().get(1).applications().isEmpty());
    ApplicationDescription readApplication = readTop.columns().get(0).applications().get(0);
    assertEquals("content/NewsListView", readApplication.contentId());
    assertEquals(DisplayMode.HIDE_DESKTOP, readApplication.display());
    assertEquals(24, readApplication.styling().margins().all());
    assertEquals("#444444", readApplication.styling().border().color());
    assertEquals(2, readApplication.styling().border().size());
    assertEquals(8, readApplication.styling().corners().all());
    assertEquals(BackgroundMode.LINEAR, readApplication.styling().background().mode());
    assertEquals("#555555", readApplication.styling().background().from());
    assertEquals("#666666", readApplication.styling().background().to());
    assertEquals(30, readApplication.styling().background().ratio());
    assertEquals("to_right", readApplication.styling().background().direction());
    assertTrue(description.bottomBars().isEmpty());
  }

  private LayoutModel build(PortalConfig site,
                            SiteContainerDescription left,
                            List<SiteContainerDescription> topbars,
                            List<SiteContainerDescription> bottomBars) throws Exception {
    return build(site, left, topbars, bottomBars, null);
  }

  private LayoutModel build(PortalConfig site,
                            SiteContainerDescription left,
                            List<SiteContainerDescription> topbars,
                            List<SiteContainerDescription> bottomBars,
                            SiteContainerDescription right) throws Exception {
    return descriptionService.toSiteLayout(new SiteLayoutUpdate(left, right, topbars, bottomBars), site, false, USER, Locale.ENGLISH);
  }

  private String refused(Executable call) {
    return assertThrows(IllegalArgumentException.class, call).getMessage();
  }

  private SiteContainerDescription sidebar(SiteContainerOptions options) {
    return new SiteContainerDescription(null, options, null, null);
  }

  private SiteContainerDescription banner(String containerId,
                                          SiteContainerOptions options,
                                          StylingDescription styling,
                                          SiteColumnDescription... columns) {
    return new SiteContainerDescription(containerId, options, styling, null, List.of(columns));
  }

  private SiteColumnDescription column(String columnId, Integer width, ApplicationDescription... applications) {
    return new SiteColumnDescription(columnId, width, List.of(applications));
  }

  private SiteColumnDescription[] storedColumns(Container banner) {
    return banner.getChildren().stream().map(cell -> column(((Container) cell).getStorageId(), null)).toArray(SiteColumnDescription[]::new);
  }

  private PortletInstance instance(long id, String contentId, String name) throws Exception {
    PortletInstance instance = instance(id, 1L, name, null, false);
    instance.setContentId(contentId);
    lenient().when(portletInstanceService.getPortletInstance(id, USER, Locale.ENGLISH, true)).thenReturn(instance);
    return instance;
  }

  /**
   * The stored site of the read tests, every element visible to the user:
   * an outer left sidebar with one application, a top banner of two cells
   * holding one application, an inner right sidebar, an empty bottom banner
   */
  private PortalConfig storedSite() {
    Container outerLeftCell = container(LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, null);
    outerLeftCell.setWidth("310");
    children(outerLeftCell, application("1", null, null));
    Container outerLeft = container(LayoutDescriptionService.SIDEBAR_TEMPLATE, null);
    children(outerLeft, outerLeftCell);
    Container outerRight = container(LayoutDescriptionService.SIDEBAR_TEMPLATE, null);
    Container topCell = container(LayoutDescriptionService.BANNER_CELL_TEMPLATE, null);
    children(topCell, application("2", null, null));
    Container top = container(LayoutDescriptionService.BANNER_TEMPLATE, "layout-banner-top-section");
    top.setHeight("57");
    children(top, topCell, container(LayoutDescriptionService.BANNER_CELL_TEMPLATE, null));
    Container bottom = container(LayoutDescriptionService.BANNER_TEMPLATE, "layout-banner-bottom-section");
    Container innerRightCell = container(LayoutDescriptionService.SIDEBAR_CELL_TEMPLATE, null);
    Container innerRight = container(LayoutDescriptionService.SIDEBAR_TEMPLATE, null);
    children(innerRight, innerRightCell);
    Container center = container(LayoutDescriptionService.SITE_MIDDLE_CENTER_TEMPLATE, null);
    children(center, container(LayoutDescriptionService.SIDEBAR_TEMPLATE, null), new PageBody(), innerRight);
    Container middle = container(LayoutDescriptionService.SITE_MIDDLE_TEMPLATE, null);
    children(middle, top, center, bottom);
    Container root = container(SiteLayoutAssembler.SITE_TEMPLATE, null);
    children(root, outerLeft, middle, outerRight);
    PortalConfig site = new PortalConfig("portal", "test", "portal_5");
    site.setPortalLayout(root);
    lenient().when(aclService.hasAccessPermission(any(), eq(USER))).thenReturn(true);
    return site;
  }

  private Container findContainer(Container parent, String template, int occurrence) {
    List<Container> matches = new ArrayList<>();
    collectContainers(parent, template, matches);
    return matches.get(occurrence);
  }

  private void collectContainers(ModelObject object, String template, List<Container> matches) {
    if (object instanceof Container container) {
      if (template.equals(container.getTemplate())) {
        matches.add(container);
      }
      if (container.getChildren() != null) {
        container.getChildren().forEach(child -> collectContainers(child, template, matches));
      }
    }
  }

  @Test
  public void siteWithoutSidebarsHasNone() {
    Container middle = container(LayoutDescriptionService.SITE_MIDDLE_TEMPLATE, null);
    Container center = container(LayoutDescriptionService.SITE_MIDDLE_CENTER_TEMPLATE, null);
    children(center, new PageBody());
    children(middle, center);
    Container root = container("system:/groovy/portal/webui/container/UISiteLayout.gtmpl", null);
    children(root, middle);

    SiteDescription description = descriptionService.toSiteDescription(new PortalConfig("portal", "test", "portal_5"),
                                                                       root,
                                                                       null,
                                                                       null,
                                                                       false);

    assertNull(description.leftSidebar());
    assertNull(description.rightSidebar());
    assertTrue(description.topbars().isEmpty());
    assertTrue(description.bottomBars().isEmpty());
    assertFalse(description.draft());
  }

  private BackgroundBlock background(String effect) {
    ModelStyle style = new ModelStyle();
    style.setBackgroundColor("#FFFFFF00");
    style.setBackgroundEffect(effect);
    return firstApplication(application("42", null, style)).styling().background();
  }

  private ApplicationDescription firstApplication(Application application) {
    Container section = container(LayoutDescriptionService.FLEX_TEMPLATE, FLEX_CLASS);
    Container cell = cell("flex-cell");
    children(cell, application);
    children(section, cell);
    return descriptionService.toPageDescription(page(section), PAGE_REF, LayoutVersion.PUBLISHED)
                             .sections()
                             .get(0)
                             .columnsContent()
                             .get(0)
                             .get(0);
  }

  /**
   * The read answers an application of a dynamic section with its height
   * turned off; moved as read into a grid cell, which offers no height, it is
   * placed with that block dropped
   */
  @Test
  public void anApplicationMovedAsReadIntoAGridCellIsPlaced() throws Exception {
    Container grid = container(LayoutDescriptionService.GRID_TEMPLATE,
                               "d-flex flex-column d-md-grid grid-cols grid-cols-xl-1 grid-rows grid-rows-xl-1");
    children(grid, cell("grid-cell grid-cell-colspan grid-cell-colspan-xl-1 grid-cell-rowspan grid-cell-rowspan-xl-1"));
    Page stored = storedPage(flexSection("5", "6"), grid);
    PageDescription read = descriptionService.toPageDescription(stored, PAGE_REF, LayoutVersion.PUBLISHED);
    SectionDescription dynamicRead = read.sections().get(0);
    ApplicationDescription moved = dynamicRead.columnsContent().get(1).get(0);
    assertEquals(Boolean.FALSE, moved.styling().height().enabled());
    SectionDescription dynamicKept = new SectionDescription(dynamicRead.sectionId(),
                                                            SectionType.DYNAMIC,
                                                            3,
                                                            null,
                                                            List.of(List.of(), List.of(dynamicRead.columnsContent().get(1).get(1)), List.of()),
                                                            null,
                                                            null,
                                                            null);
    SectionDescription gridRead = read.sections().get(1);
    SectionDescription gridKept = new SectionDescription(gridRead.sectionId(),
                                                         SectionType.GRID,
                                                         1,
                                                         1,
                                                         null,
                                                         List.of(new CellDescription(gridRead.cells().get(0).cellId(), 1, 1, null, null, moved)),
                                                         null,
                                                         null);

    LayoutModel result = toPageLayout(List.of(dynamicKept, gridKept), stored);

    LayoutModel placed = result.getChildren().get(0).getChildren().get(1).getChildren().get(0).getChildren().get(0);
    assertEquals("5", placed.getStorageId());
    assertNull(placed.getHeight());
  }

  @Test
  public void anApplicationMovedIntoAGridCellLeavesItsHeightBehind() throws Exception {
    Container grid = container(LayoutDescriptionService.GRID_TEMPLATE,
                               "d-flex flex-column d-md-grid grid-cols grid-cols-xl-1 grid-rows grid-rows-xl-1");
    children(grid, cell("grid-cell grid-cell-colspan grid-cell-colspan-xl-1 grid-cell-rowspan grid-cell-rowspan-xl-1"));
    Container dynamic = flexSection("5", "6");
    ((Application) ((Container) dynamic.getChildren().get(1)).getChildren().get(0)).setHeight("300px");
    Page stored = storedPage(dynamic, grid);
    PageDescription read = descriptionService.toPageDescription(stored, PAGE_REF, LayoutVersion.PUBLISHED);
    ApplicationDescription withHeight = read.sections().get(0).columnsContent().get(1).get(0);
    assertEquals(Boolean.TRUE, withHeight.styling().height().enabled());
    SectionDescription gridKept = new SectionDescription(read.sections().get(1).sectionId(),
                                                         SectionType.GRID,
                                                         1,
                                                         1,
                                                         null,
                                                         List.of(new CellDescription(read.sections().get(1).cells().get(0).cellId(),
                                                                                     1,
                                                                                     1,
                                                                                     null,
                                                                                     null,
                                                                                     new ApplicationDescription("5", null, null, null, null, null, null, false, null))),
                                                         null,
                                                         null);

    LayoutModel result = toPageLayout(List.of(gridKept), stored);

    LayoutModel placed = result.getChildren().get(0).getChildren().get(0).getChildren().get(0).getChildren().get(0);
    assertEquals("5", placed.getStorageId());
    assertNull(placed.getHeight());
  }

  private LayoutModel toPageLayout(List<SectionDescription> sections, Page stored) throws Exception {
    return descriptionService.toPageLayout(sections, stored, USER, Locale.ENGLISH);
  }

  private void assertPageRefused(Class<? extends Exception> type, String refusal, List<SectionDescription> sections) {
    assertPageRefused(type, refusal, sections, storedPage());
  }

  private void assertPageRefused(Class<? extends Exception> type, String refusal, List<SectionDescription> sections, Page stored) {
    assertEquals(refusal, assertThrows(type, () -> toPageLayout(sections, stored)).getMessage());
  }

  private SectionDescription dynamic(Integer columns, List<List<ApplicationDescription>> content) {
    return new SectionDescription(null, SectionType.DYNAMIC, columns, null, content, null, null, null);
  }

  private SectionDescription grid(int columns, int rows, CellDescription... cells) {
    return new SectionDescription(null, SectionType.GRID, columns, rows, null, List.of(cells), null, null);
  }

  /**
   * A stored three-column dynamic section whose middle column holds the two
   * given windows
   */
  private Container flexSection(String firstWindow, String secondWindow) {
    String cellClass = "flex-cell grid-cell-colspan grid-cell-colspan-xl-4 grid-cell-rowspan grid-cell-rowspan-xl-1";
    Container section = container(LayoutDescriptionService.FLEX_TEMPLATE, FLEX_CLASS);
    Container middle = cell(cellClass);
    children(middle, application(firstWindow, null, null), application(secondWindow, null, null));
    children(section, cell(cellClass), middle, cell(cellClass));
    return section;
  }

  private Page storedPage(Container... sections) {
    Container parent = container(EntityMapper.PAGE_LAYOUT_TEMPLATE, null);
    children(parent, sections);
    Page page = new Page("page");
    children(page, parent);
    return page;
  }

  @SneakyThrows
  private Container shippedSection(String nameId) {
    try (InputStream inputStream = getClass().getClassLoader().getResourceAsStream("section-templates.json")) {
      JsonNode descriptors = JSON.readTree(inputStream).get("descriptors");
      for (JsonNode descriptor : descriptors) {
        if (nameId.equals(descriptor.get("nameId").asString())) {
          LayoutModel model = JSON.readValue(descriptor.get("content").asString(), LayoutModel.class);
          return (Container) EntityMapper.toModelObject(model);
        }
      }
    }
    throw new IllegalStateException("No shipped section template named " + nameId);
  }

  private Container page(Container section) {
    Container parent = container(EntityMapper.PAGE_LAYOUT_TEMPLATE, null);
    children(parent, section);
    Container page = new Container("page");
    children(page, parent);
    return page;
  }

  private Container cell(String cssClass) {
    return container(LayoutDescriptionService.CELL_TEMPLATE, cssClass);
  }

  /**
   * The image path through the real chain: the placeholder a claimed id
   * stands as passes LayoutStyleValidator, and the consumption keys the image
   * on the live page and the styled element; the next case covers the copy
   */
  @Test
  public void aNewImageOfAStyledPageSurvivesValidationAsAPlaceholderKeyedOnTheLivePage() throws Exception {
    Container section = container(LayoutDescriptionService.FLEX_TEMPLATE, "layout-section");
    children(section, container(LayoutDescriptionService.CELL_TEMPLATE, null));
    Page stored = storedPage(section);
    ImageConsumption images = new ImageConsumption("page_44", "u1"::equals);
    StylingDescription styling = new StylingDescription(null, null, null,
                                                        new BackgroundBlock(true, null, "#222222", null, null, null, null, null, null,
                                                                            new BackgroundImageBlock("u1", null, null, null, null, null, null, null)),
                                                        null, null);

    LayoutModel result = descriptionService.toStyledPage(List.of(new ElementStyling(section.getStorageId(), styling, null)), stored, USER, images);

    LayoutModel written = result.getChildren().get(0).getChildren().get(0);
    assertEquals("upload_u1", written.getBackgroundImage());
    assertEquals("cover", written.getBackgroundSize());
    assertEquals(new ImageTarget("containerBackground", "page_44_" + section.getStorageId()), images.getTargets().get("u1"));
    images.setUrl("u1", "/portal/rest/v1/social/attachments/containerBackground/page_44_" + section.getStorageId() + "/9");
    assertEquals("/portal/rest/v1/social/attachments/containerBackground/page_44_" + section.getStorageId() + "/9", images.resolve(written.getBackgroundImage()));
  }

  @Test
  public void aNewImageOfANewSectionInARebuiltPageIsKeyedOnItsUploadId() throws Exception {
    ImageConsumption images = new ImageConsumption("page_44", "u1"::equals);
    StylingDescription styling = new StylingDescription(null, null, null,
                                                        new BackgroundBlock(true, null, null, null, null, null, null, null, null,
                                                                            new BackgroundImageBlock("u1", null, "contain", "top left", null, null, null, null)),
                                                        null, null);
    SectionDescription section = new SectionDescription(null, SectionType.DYNAMIC, 1, null, List.of(List.of()), null, styling, null);

    LayoutModel result = descriptionService.toPageLayout(List.of(section), storedPage(), USER, Locale.ENGLISH, images);

    LayoutModel written = result.getChildren().get(0).getChildren().get(0);
    assertEquals("upload_u1", written.getBackgroundImage());
    assertEquals("contain", written.getBackgroundSize());
    assertEquals("top left", written.getBackgroundPosition());
    assertEquals(new ImageTarget("containerBackground", "page_44_u1"), images.getTargets().get("u1"));
  }

  private Container container(String template, String cssClass) {
    Container container = new Container(String.valueOf(System.nanoTime()));
    container.setTemplate(template);
    container.setCssClass(cssClass);
    container.setChildren(new ArrayList<>());
    return container;
  }

  private Application application(String storageId, String cssClass, ModelStyle style) {
    Application application = new Application(storageId);
    application.setState(new PersistentApplicationState(storageId));
    application.setCssClass(cssClass);
    application.setCssStyle(style);
    return application;
  }

  private void children(Container container, ModelObject... children) {
    container.setChildren(new ArrayList<>(List.of(children)));
  }

  private NodeLabel nodeLabel(String english) {
    NodeLabel nodeLabel = new NodeLabel();
    nodeLabel.setDefaultLanguage("en");
    nodeLabel.setLabels(Map.of("en", english));
    return nodeLabel;
  }

  private PageState pageState(String type, String link, String editPermission, String... accessPermissions) {
    PageState state = mock(PageState.class);
    lenient().when(state.getType()).thenReturn(type);
    lenient().when(state.getLink()).thenReturn(link);
    lenient().when(state.getEditPermission()).thenReturn(editPermission);
    lenient().when(state.getAccessPermissions()).thenReturn(accessPermissions.length == 0 ? null : List.of(accessPermissions));
    return state;
  }

  private PortletInstance widgetApplication() {
    PortletInstance application = new PortletInstance();
    application.setContentId(WIDGET_CONTENT_ID);
    application.setName("Widget");
    application.setPreferences(new ArrayList<>(List.of(new PortletInstancePreference("data.init", "{}"))));
    return application;
  }

  private PortletInstance instance(long id, long categoryId, String name, String description, boolean disabled) {
    PortletInstance instance = new PortletInstance();
    instance.setId(id);
    instance.setCategoryId(categoryId);
    instance.setName(name);
    instance.setDescription(description);
    instance.setDisabled(disabled);
    instance.setContentId(id == 10L ? "content/NewsListView" : "layout/Links");
    return instance;
  }

  @SuppressWarnings("unchecked")
  private NodeContext<NodeContext<Object>> node(long id, String name, PageKey pageRef, Visibility visibility) {
    NodeContext<NodeContext<Object>> node = mock(NodeContext.class);
    lenient().when(node.getId()).thenReturn(String.valueOf(id));
    lenient().when(node.getName()).thenReturn(name);
    NodeState.Builder builder = new NodeState.Builder().pageRef(pageRef).visibility(visibility).label("Label").target("NEW_TAB");
    if (visibility == Visibility.TEMPORAL) {
      builder.startPublicationTime(1000L).endPublicationTime(2000L);
    }
    lenient().when(node.getState()).thenReturn(builder.build());
    lenient().when(node.getNodeCount()).thenReturn(0);
    return node;
  }

  @SafeVarargs
  private void nodes(NodeContext<NodeContext<Object>> parent, NodeContext<NodeContext<Object>>... children) {
    when(parent.getNodeCount()).thenReturn(children.length);
    for (int i = 0; i < children.length; i++) {
      when(parent.get(i)).thenReturn(children[i]);
    }
  }

  /**
   * Every window copied for a new draft has its preferences generated for a
   * draft of the same window, as createDraftSite generates them
   */
  private void assertCopiedForADraft() {
    ArgumentCaptor<PortletInstanceContext> contexts = ArgumentCaptor.forClass(PortletInstanceContext.class);
    verify(portletInstanceService, atLeastOnce()).expandPortletPreferences(any(), contexts.capture());
    assertTrue(contexts.getAllValues()
                       .stream()
                       .allMatch(c -> !c.isExport() && c.getProperties() != null
                                      && "true".equals(c.getProperties().get(PortletInstanceContext.DRAFT_PROPERTY))));
  }

}
