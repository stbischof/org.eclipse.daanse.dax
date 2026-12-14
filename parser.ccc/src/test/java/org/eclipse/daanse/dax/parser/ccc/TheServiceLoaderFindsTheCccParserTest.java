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
package org.eclipse.daanse.dax.parser.ccc;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.ServiceLoader;

import org.eclipse.daanse.dax.parser.api.DaxParserException;
import org.eclipse.daanse.dax.parser.api.DaxParserProvider;
import org.junit.jupiter.api.Test;

/**
 * Outside OSGi a caller that knows only the parser api finds the ccc parser through {@link ServiceLoader}, by the
 * entry of the provider interface in META-INF/services.
 */
class TheServiceLoaderFindsTheCccParserTest {

    @Test
    void theServiceLoaderFindsTheProviderAndItParses() throws DaxParserException {
        List<DaxParserProvider> found = ServiceLoader.load(DaxParserProvider.class).stream()
                .map(ServiceLoader.Provider::get).toList();

        assertThat(found).as("the providers the service loader finds")
                .hasAtLeastOneElementOfType(CCCDaxParserProvider.class);
        DaxParserProvider ccc = found.stream().filter(CCCDaxParserProvider.class::isInstance).findFirst()
                .orElseThrow();
        assertThat(ccc.newParser("EVALUATE {1}").parseDaxStatement().evaluateStatements())
                .as("the statements parsed by the provider found").hasSize(1);
    }
}
