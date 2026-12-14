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
package org.eclipse.daanse.dax.transform.mdx;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.eclipse.daanse.olap.api.element.Level;
import org.junit.jupiter.api.Test;

/**
 * Verifies that the Mockito/byte-buddy version override can mock the
 * Java-25 class files of olap.api. If this test fails, the golden test
 * fixtures must fall back to hand-written fakes.
 */
class MockingSmokeTest {

    @Test
    void mocksOlapApiInterfaces() {
        Level level = mock(Level.class);
        when(level.getUniqueName()).thenReturn("[Product].[Line].[Line]");
        assertThat(level.getUniqueName()).isEqualTo("[Product].[Line].[Line]");
    }
}
