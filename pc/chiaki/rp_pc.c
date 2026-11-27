// SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL
//
// ReCaption pro PC / Mac: doplňky ke společné vrstvě ios/chiaki/plchiaki.c (spojení a spárování s PS5),
// které potřebuje jen počítač. Krok 1 (spojení bez obrazu) nic navíc nepotřebuje – sem později dekodér obrazu,
// zvuk a ovladač pro hraní přímo na PC.

#include "plchiaki.h"

/** Verze vrstvy pro PC – okno aplikace ji zapíše do Záznamu (ověření, že se načetla správná knihovna). */
int rp_pc_version(void) { return 1; }
