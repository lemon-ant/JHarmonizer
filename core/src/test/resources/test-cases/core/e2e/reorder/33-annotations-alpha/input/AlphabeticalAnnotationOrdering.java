// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0

@LongerName
@Short("abcdefghijklmnopqrstuvwxyz")
@Bee
@Zx
class AlphabeticalAnnotationOrdering {}

@interface Zx {}

@interface Bee {}

@interface Short {
    String value();
}

@interface LongerName {}
