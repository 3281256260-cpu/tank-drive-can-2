// SPDX-License-Identifier: MIT
// Compatibility adapter ONLY for Phoenix Tools 26.50.0-alpha-1 + CCI 5.36.0.
// Short SRX firmware responses have DLC=4. CCI decodes an eight-byte payload,
// including a feature bit beyond that DLC. Normalize unused receive bytes;
// do not alter valid payload, DLC, firmware checks, transmit or enable logic.
#include "RxTail.h"
#include <atomic>
#include <dlfcn.h>

namespace {
// ABI verified against CTRE alpha1 canframe.hpp and the deployed AArch64 ELF.
struct Frame {
  std::uint32_t arbId;
  std::uint64_t hardwareTimestamp;
  std::uint64_t softwareTimestamp;
  std::uint8_t data[64];
  std::uint32_t flags;
  std::uint8_t length;
};
static_assert(sizeof(Frame) == 96);
static_assert(offsetof(Frame, data) == 24);
static_assert(offsetof(Frame, flags) == 88);
static_assert(offsetof(Frame, length) == 92);
using Receive = void (*)(std::uint32_t, Frame&, std::int32_t*, const char*, bool);
constexpr const char* symbol =
    "_ZN4ctre7phoenix8platform3can22CANComm_ReceiveMessageEjRNS2_10canframe_tEPiPKcb";
std::atomic<Receive> original{nullptr};
std::atomic<std::uint64_t> normalized{0};
}

extern "C" void normalizeReceive(std::uint32_t id, Frame& frame,
    std::int32_t* status, const char* bus, bool printError) asm(
    "_ZN4ctre7phoenix8platform3can22CANComm_ReceiveMessageEjRNS2_10canframe_tEPiPKcb");

extern "C" void normalizeReceive(std::uint32_t id, Frame& frame,
    std::int32_t* status, const char* bus, bool printError) {
  auto receive = original.load(std::memory_order_acquire);
  if (!receive || !status) {
    if (status) *status = -100;
    return;
  }
  receive(id, frame, status, bus, printError);
  if (*status != 0) return;  // Preserve vendor failures unchanged.
  if (!drive::normalizeRxTail(frame.data, frame.length)) {
    *status = -100;
    return;
  }
  if (frame.length < sizeof(frame.data)) normalized.fetch_add(1, std::memory_order_relaxed);
}

// JNI primitive ABI: (JNIEnv*, jclass) -> jint. No JNI headers/runtime calls
// are needed. Promote only this adapter to GLOBAL before CCI is loaded.
extern "C" std::int32_t
Java_com_nextinnovation_team8214_subsystem_drive_PhoenixRxNormalizer_installNative(
    void*, void*) {
  void* tools = dlopen("libCTRE_PhoenixTools.so", RTLD_NOW | RTLD_LOCAL);
  if (!tools) return 1;
  auto receive = reinterpret_cast<Receive>(dlsym(tools, symbol));
  if (!receive || receive == &normalizeReceive) return 2;
  original.store(receive, std::memory_order_release);
  Dl_info info{};
  if (!dladdr(reinterpret_cast<void*>(&normalizeReceive), &info)) return 3;
  if (!dlopen(info.dli_fname, RTLD_NOW | RTLD_GLOBAL | RTLD_NOLOAD)) return 4;
  return 0;
}

extern "C" std::int64_t
Java_com_nextinnovation_team8214_subsystem_drive_PhoenixRxNormalizer_normalizedFrames(
    void*, void*) {
  return static_cast<std::int64_t>(normalized.load(std::memory_order_relaxed));
}
