// SPDX-License-Identifier: MIT
#pragma once
#include <cstddef>
#include <cstdint>
#include <cstring>

namespace drive {
// Never change bytes covered by the reported DLC. Invalid lengths fail closed.
inline bool normalizeRxTail(std::uint8_t* data, std::size_t length) {
  constexpr std::size_t capacity = 64;
  if (length > capacity) return false;
  std::memset(data + length, 0, capacity - length);
  return true;
}
}  // namespace drive
