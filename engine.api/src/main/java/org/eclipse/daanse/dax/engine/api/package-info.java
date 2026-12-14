/*
 * Copyright (c) 2026 Contributors to the Eclipse Foundation.
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *   Stefan Bischof (bipolis.org) - initial
 */

/**
 * Vertraege der DAX-Engine: beantwortet DAX-Anfragen direkt gegen
 * relationale Daten, deren Metadaten als CWM-Schemas plus
 * cwmx-Tabular-Side-Car vorliegen. Vollstaendig unabhaengig vom
 * DAX-&gt;MDX-Pfad ({@code transform.*}) und von olap/MDX; die
 * SQL-Erzeugung laeuft ueber das daanse-sql-Statement-Modell.
 * Zugriffskontrolle findet in dieser Ausbaustufe bewusst nicht statt.
 */
@org.osgi.annotation.bundle.Export
@org.osgi.annotation.versioning.Version("0.0.1")
package org.eclipse.daanse.dax.engine.api;
