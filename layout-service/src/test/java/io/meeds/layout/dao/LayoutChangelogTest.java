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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
 */
package io.meeds.layout.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import io.meeds.layout.entity.PageTemplateEntity;
import io.meeds.layout.entity.PortletInstanceEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Table;
import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;

/**
 * Runs layout's master changelog on HSQLDB: the newsletter columns of eXIP
 * 8.0.0.64 apply, roll back and apply again, the rows a database already holds
 * are not offered in newsletters, and both tables hold every column their
 * entity maps. The other engines are not run here.
 */
class LayoutChangelogTest {

  private static final String       MASTER_CHANGELOG     = "changelog/layout-rdbms.db.changelog-master.xml";

  private static final String       CHANGELOG            = "changelog/layout-rdbms.db.changelog-1.0.0.xml";

  /** The prefix of the changesets eXIP 8.0.0.64 adds, which this test guards */
  private static final String       EXIP_CHANGESET       = "1.0.0-exip-8.0.0.64-";

  private static final String       FIRST_CHANGESET      = EXIP_CHANGESET + "01";

  /** The column types the eXIP's changesets use, spelled as they spell them */
  private static final Pattern      ALLOWED_TYPE         = Pattern.compile("BOOLEAN");

  /** The engines every changeset of the eXIP names */
  private static final Set<String>  ENGINES              = Set.of("mysql", "postgresql", "hsqldb");

  /** Raw SQL, whose column types no attribute check reads */
  private static final List<String> RAW_SQL_ELEMENTS     = List.of("sql", "sqlfile", "createprocedure");

  private static final String       NEWSLETTER_COLUMN    = "NEWSLETTER";

  private static final List<String> NEWSLETTER_TABLES    = List.of("PORTAL_APPLICATIONS", "LAYOUT_PAGE_TEMPLATES");

  private Connection                connection;

  @BeforeEach
  void openDatabase() throws SQLException {
    connection = DriverManager.getConnection("jdbc:hsqldb:mem:layout-changelog-" + System.nanoTime(), "sa", "");
  }

  @AfterEach
  void dropDatabase() throws SQLException {
    try (Statement statement = connection.createStatement()) {
      statement.execute("SHUTDOWN");
    }
    connection.close();
  }

  @Test
  void testNewsletterColumnsRollBackAndApplyAgain() throws Exception {
    liquibase().update(new Contexts(), new LabelExpression());
    assertNewsletterColumns(true);

    liquibase().rollback(changesetsSince(FIRST_CHANGESET), new Contexts(), new LabelExpression());
    assertNewsletterColumns(false);
    assertTrue(columnExists("PORTAL_APPLICATIONS", "IS_DISABLED"));
    assertTrue(columnExists("LAYOUT_PAGE_TEMPLATES", "DISABLED"));

    liquibase().update(new Contexts(), new LabelExpression());
    assertNewsletterColumns(true);
  }

  @Test
  void testRowsADatabaseHoldsAreNotOfferedInNewsletters() throws Exception {
    liquibase().update(new Contexts(), new LabelExpression());
    liquibase().rollback(changesetsSince(FIRST_CHANGESET), new Contexts(), new LabelExpression());
    assertNewsletterColumns(false);
    execute("INSERT INTO PORTAL_APP_CATEGORIES (ID) VALUES (1)");
    execute("INSERT INTO PORTAL_APPLICATIONS (CATEGORY_ID, CONTENT_ID) VALUES (1, 'content/Image')");
    execute("INSERT INTO LAYOUT_PAGE_TEMPLATES (CONTENT) VALUES ('{}')");

    liquibase().update(new Contexts(), new LabelExpression());

    for (String table : NEWSLETTER_TABLES) {
      assertEquals(1, count("SELECT COUNT(*) FROM " + table), table);
      assertEquals(1, count("SELECT COUNT(*) FROM " + table + " WHERE " + NEWSLETTER_COLUMN + " = FALSE"), table);
    }
  }

  @Test
  void testTablesHoldEveryColumnTheEntitiesMap() throws Exception {
    liquibase().update(new Contexts(), new LabelExpression());

    Map<Class<?>, Integer> mappedColumns = Map.of(PortletInstanceEntity.class, 9,
                                                  PageTemplateEntity.class, 6);
    for (Map.Entry<Class<?>, Integer> entity : mappedColumns.entrySet()) {
      String table = entity.getKey().getAnnotation(Table.class).name();
      int mapped = 0;
      for (Field field : entity.getKey().getDeclaredFields()) {
        Column column = field.getAnnotation(Column.class);
        if (column != null) {
          mapped++;
          assertTrue(columnExists(table, column.name()), table + "." + column.name());
        }
      }
      assertEquals(entity.getValue(), mapped, table);
    }
  }

  /**
   * The changelog is read as Liquibase reads it, element by local name, for the
   * changesets of eXIP 8.0.0.64 (the older ones predate these rules): each names
   * HSQLDB, MySQL and PostgreSQL in its dbms, never by negation; every attribute
   * whose name ends in Type holds a type from the allowlist, so no national type
   * (NVARCHAR and its aliases, a 3-byte charset on MySQL) comes in; no raw SQL,
   * as an element or as an element's own text; no rewrite of the generated SQL;
   * and a rollback written out, holding at least one change. A changeset needing
   * another type, raw SQL or a rewrite changes this test knowingly.
   */
  @Test
  void testExipChangesetsNameTheirEnginesTypesAndRollback() throws Exception {
    Document document;
    try (InputStream changelog = getClass().getClassLoader().getResourceAsStream(CHANGELOG)) {
      DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setNamespaceAware(true);
      document = factory.newDocumentBuilder().parse(changelog);
    }
    List<Element> changeSets = elements(document.getDocumentElement(), "changeSet").stream()
                                                                                    .filter(changeSet -> changeSet.getAttribute("id")
                                                                                                                  .startsWith(EXIP_CHANGESET))
                                                                                    .toList();
    assertEquals(2, changeSets.size());
    int declaredTypes = 0;
    for (Element changeSet : changeSets) {
      String id = changeSet.getAttribute("id");
      Set<String> engines = Arrays.stream(changeSet.getAttribute("dbms").split(","))
                                  .map(String::trim)
                                  .collect(Collectors.toSet());
      assertEquals(ENGINES, engines, id + ": the engines it targets, named");
      for (Element element : elements(changeSet, null)) {
        NamedNodeMap attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
          Node attribute = attributes.item(i);
          if (localName(attribute).toLowerCase().endsWith("type")) {
            declaredTypes++;
            assertTrue(ALLOWED_TYPE.matcher(attribute.getNodeValue()).matches(),
                       id + ": type outside the allowlist: " + localName(attribute) + "=" + attribute.getNodeValue());
          }
        }
        assertFalse(RAW_SQL_ELEMENTS.contains(localName(element).toLowerCase()), id + ": raw SQL <" + localName(element) + ">");
        assertTrue(ownText(element).isBlank(), id + ": raw SQL as the text of <" + localName(element) + ">");
      }
      assertTrue(elements(changeSet, "modifySql").isEmpty(), id + ": a rewrite of the generated SQL");
      List<Element> rollbacks = elements(changeSet, "rollback");
      assertEquals(1, rollbacks.size(), id + ": one rollback, written out");
      assertFalse(elements(rollbacks.get(0), null).isEmpty(), id + ": an empty rollback suppresses every automatic one");
    }
    assertTrue(declaredTypes > 0);
  }

  private void assertNewsletterColumns(boolean present) throws SQLException {
    for (String table : NEWSLETTER_TABLES) {
      assertEquals(present, columnExists(table, NEWSLETTER_COLUMN), table + "." + NEWSLETTER_COLUMN);
    }
  }

  private Liquibase liquibase() throws Exception {
    Database database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(new JdbcConnection(connection));
    return new Liquibase(MASTER_CHANGELOG, new ClassLoaderResourceAccessor(), database);
  }

  /**
   * @return how many changesets ran from the given one to the end of the
   *         changelog: later deliveries add theirs after it
   */
  private int changesetsSince(String firstId) throws SQLException {
    return count("SELECT COUNT(*) FROM DATABASECHANGELOG WHERE ORDEREXECUTED >= "
        + "(SELECT ORDEREXECUTED FROM DATABASECHANGELOG WHERE ID = '" + firstId + "')");
  }

  private void execute(String sql) throws SQLException {
    try (Statement statement = connection.createStatement()) {
      statement.executeUpdate(sql);
    }
  }

  private int count(String sql) throws SQLException {
    try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
      rows.next();
      return rows.getInt(1);
    }
  }

  private boolean columnExists(String table, String column) throws SQLException {
    try (ResultSet rows = connection.getMetaData().getColumns(null, null, table, column)) {
      return rows.next();
    }
  }

  /**
   * @return the descendant elements of the parent, all of them or those of
   *         the given local name, whatever their namespace prefix
   */
  private List<Element> elements(Element parent, String localName) {
    NodeList nodes = parent.getElementsByTagNameNS("*", localName == null ? "*" : localName);
    List<Element> elements = new ArrayList<>();
    for (int i = 0; i < nodes.getLength(); i++) {
      elements.add((Element) nodes.item(i));
    }
    return elements;
  }

  /**
   * @return the text the element holds directly, which Liquibase runs as raw
   *         SQL in a rollback
   */
  private String ownText(Element element) {
    StringBuilder text = new StringBuilder();
    NodeList children = element.getChildNodes();
    for (int i = 0; i < children.getLength(); i++) {
      Node child = children.item(i);
      if (child.getNodeType() == Node.TEXT_NODE || child.getNodeType() == Node.CDATA_SECTION_NODE) {
        text.append(child.getNodeValue());
      }
    }
    return text.toString();
  }

  private String localName(Node node) {
    return node.getLocalName() == null ? node.getNodeName() : node.getLocalName();
  }

}
