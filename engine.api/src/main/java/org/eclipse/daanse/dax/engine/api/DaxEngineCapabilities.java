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
package org.eclipse.daanse.dax.engine.api;

import org.eclipse.daanse.cwm.model.cwmx.tabular.ModelCapabilities;
import org.eclipse.daanse.cwm.model.cwmx.tabular.TabularFactory;

/**
 * Die eine Wahrheitsquelle dafuer, welche Faehigkeits-Flags des
 * Tabular-Modells diese Engine-Version tatsaechlich bedient. Ein Flag ist
 * ein Versprechen an Clients (CSDL {@code bi:ModelCapabilities}) und wird
 * hier erst bejaht, wenn das Konstrukt real beantwortet wird.
 */
public final class DaxEngineCapabilities {

    private DaxEngineCapabilities() {
    }

    /**
     * Setzt die von dieser Engine-Version bedienten Flags:
     * SUMMARIZECOLUMNS, Variablen (VAR ... RETURN) und TOPN mit
     * Ties-Semantik. TREATAS bleibt unbejaht (nicht unterstuetzt).
     *
     * @param capabilities das zu markierende Capabilities-Objekt
     */
    public static void declareSupported(ModelCapabilities capabilities) {
        capabilities.setSummarizeColumns(true);
        capabilities.setVariables(true);
        capabilities.setTopNTies(true);
    }

    /** @return frisches Capabilities-Objekt mit den bedienten Flags */
    public static ModelCapabilities supported() {
        ModelCapabilities capabilities = TabularFactory.eINSTANCE.createModelCapabilities();
        declareSupported(capabilities);
        return capabilities;
    }
}
