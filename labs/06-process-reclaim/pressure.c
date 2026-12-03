#include <errno.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <unistd.h>

int main(int argc, char **argv) {
    if (argc != 2) {
        fprintf(stderr, "usage: pressure LIMIT_MIB\n");
        return 2;
    }

    char *end = NULL;
    errno = 0;
    long limit = strtol(argv[1], &end, 10);
    if (errno || end == argv[1] || *end != '\0' || limit < 16 || limit > 1200 || limit % 16 != 0) {
        fprintf(stderr, "limit must be a multiple of 16 MiB between 16 and 1200\n");
        return 2;
    }

    const size_t chunk = 16 * 1024 * 1024;
    uint32_t fixture[4096];
    uint32_t state = 0x13579bdf;
    for (size_t index = 0; index < sizeof(fixture) / sizeof(fixture[0]); index++) {
        state ^= state << 13;
        state ^= state >> 17;
        state ^= state << 5;
        fixture[index] = state;
    }
    for (long allocated = 16; allocated <= limit; allocated += 16) {
        unsigned char *pages = mmap(NULL, chunk, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
        if (pages == MAP_FAILED) {
            perror("mmap");
            return 1;
        }
        // Populate whole pages so the fixture exercises pressure even when ZRAM is active.
        for (size_t offset = 0; offset < chunk; offset += sizeof(fixture)) {
            memcpy(pages + offset, fixture, sizeof(fixture));
        }
        printf("allocated_mib=%ld\n", allocated);
        fflush(stdout);
        usleep(60000);
    }
    sleep(8);
    return 0;
}
