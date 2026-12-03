#include <array>
#include <cstdint>
#include <jni.h>

namespace {
constexpr unsigned kCount = 8192;
constexpr unsigned kMask = kCount - 1;

struct Entry {
    unsigned key;
    uint32_t weight;
};

struct Corpus {
    std::array<Entry, kCount> entries{};
    std::array<unsigned, kCount> positions{};

    Corpus() {
        for (unsigned i = 0; i < kCount; ++i) {
            const unsigned key = (i * 4051u + 97u) & kMask;
            entries[i] = {key, key * 0x9e3779b9u + 541u};
            positions[key] = i;
        }
    }
};

const Corpus kCorpus;
}  // namespace

extern "C" __attribute__((noinline)) uint32_t feed_lookup_scan(unsigned key) {
    for (const Entry& entry : kCorpus.entries) {
        if (entry.key == key) return entry.weight;
    }
    return 0;
}

extern "C" __attribute__((noinline)) uint32_t feed_lookup_index(unsigned key) {
    return kCorpus.entries[kCorpus.positions[key]].weight;
}

extern "C" __attribute__((noinline)) uint32_t feed_score(uint32_t weight, unsigned position) {
    uint32_t state = weight ^ position;
    for (int i = 0; i < 24; ++i) {
        state ^= state << 13;
        state ^= state >> 17;
        state ^= state << 5;
    }
    return state;
}

extern "C" JNIEXPORT jlong JNICALL
Java_dev_learninglab_performance_NativeFeedActivity_nativeRank(JNIEnv*, jobject, jboolean indexed) {
    auto lookup = indexed ? feed_lookup_index : feed_lookup_scan;
    uint64_t sum = 0;
    for (unsigned i = 0; i < 2048; ++i) {
        const unsigned key = (i * 1171u + 29u) & kMask;
        sum += feed_score(lookup(key), i);
    }
    return static_cast<jlong>(sum);
}
