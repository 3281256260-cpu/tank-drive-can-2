// SPDX-License-Identifier: MIT
#include "../../main/native/RxTail.h"
#include <array>
#include <cassert>
#include <cstdio>

int main() {
  for (std::size_t length : {0, 4, 8, 64}) {
    std::array<std::uint8_t, 64> data;
    data.fill(0xa5);
    assert(drive::normalizeRxTail(data.data(), length));
    for (std::size_t i = 0; i < 64; ++i) assert(data[i] == (i < length ? 0xa5 : 0));
  }
  std::array<std::uint8_t, 64> firmware;
  firmware.fill(0xff);  // Reproduce the stale eighth-byte feature flag.
  firmware[0] = 0x16; firmware[1] = 0x01; firmware[2] = 1; firmware[3] = 8;
  assert(drive::normalizeRxTail(firmware.data(), 4));
  assert(firmware[0] == 0x16 && firmware[1] == 1 && firmware[2] == 1 && firmware[3] == 8);
  assert((firmware[7] & 1) == 0);
  auto before = firmware;
  assert(!drive::normalizeRxTail(firmware.data(), 65));
  assert(firmware == before);
  std::puts("RX tail tests passed: DLC 0/4/8/64, firmware preservation, invalid length.");
}
