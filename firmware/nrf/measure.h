#pragma once
#include <stdbool.h>
#include <stdint.h>

typedef struct {
  int32_t history[3], filtered, zero, previous, trend;
  unsigned index;
  bool ready;
} Measure;

static inline int32_t magnitude(int32_t v) { return v < 0 ? -v : v; }
static inline int32_t median(int32_t a, int32_t b, int32_t c) {
  if (a > b) {
    int32_t t = a;
    a = b;
    b = t;
  }
  return c < a ? a : c > b ? b : c;
}
static inline void measure(Measure *m, int32_t x) {
  m->history[m->index++ % 3] = x;
  if (!m->ready && m->index < 3)
    return;
  int32_t mid = median(m->history[0], m->history[1], m->history[2]);
  if (!m->ready) {
    m->ready = true;
    m->previous = m->zero = m->filtered = mid;
  }
  int32_t delta = mid - m->filtered;
  // Bypass smoothing for steps and continuous pours, including removals.
  int32_t slope = mid - m->previous;
  bool pouring =
      (slope > 120 && m->trend > 120) || (slope < -120 && m->trend < -120);
  m->filtered += magnitude(delta) > 600 || pouring ? delta : delta / 4;
  m->previous = mid;
  m->trend = slope;
}
static inline int32_t grams(const Measure *m, int32_t counts_per_kg) {
  int64_t mass = (int64_t)(m->filtered - m->zero) * 1000;
  if (counts_per_kg < 0) {
    mass = -mass;
    counts_per_kg = -counts_per_kg;
  }
  return (mass + (mass < 0 ? -1 : 1) * (counts_per_kg / 2)) / counts_per_kg;
}
