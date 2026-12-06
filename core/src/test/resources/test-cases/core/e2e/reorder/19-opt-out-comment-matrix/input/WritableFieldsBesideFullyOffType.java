// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0

class WritableFieldsBesideFullyOffType {

    /* @jharmonizer:fully-off */
    static class Inner {
        java.util.List<String> values;
        int z;   int a;
    }

    int b;
    int a;
}
