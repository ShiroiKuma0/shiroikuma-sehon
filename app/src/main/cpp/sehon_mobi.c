/** @file sehon_mobi.c
 *
 * A Kindle book (MOBI, AZW3) as a plain EPUB, through libmobi, for 白い熊 製本.
 *
 * The writing of the archive follows create_epub() of libmobi's tools/mobitool.c:
 * Copyright (c) 2020 Bartek Fabiszewski, http://www.fabiszewski.net
 * Licensed under LGPL, either version 3, or any later. See <http://www.gnu.org/licenses/>
 *
 * A book that is locked is refused: libmobi is built here without its decryption
 * (no USE_ENCRYPTION, no encryption.c), and no key is ever set.
 *
 * To try it on the PC, in this directory:
 *   gcc -std=c99 -O2 -D_POSIX_C_SOURCE=200809L -DUSE_XMLWRITER -DUSE_MINIZ -DSEHON_HOST \
 *       -Ilibmobi -o sehon_mobi sehon_mobi.c libmobi/[a-z]*.c -lm
 *   ./sehon_mobi book.azw3 out.epub      (prints the code: 0 done, 3 locked)
 */

#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <mobi.h>

#define MINIZ_HEADER_FILE_ONLY
#define MINIZ_NO_ZLIB_COMPATIBLE_NAMES
#include "libmobi/miniz.c"

#define SEHON_OK 0
#define SEHON_NO_FILE 1
#define SEHON_NO_BOOK 2
#define SEHON_LOCKED 3
#define SEHON_NO_TEXT 4
#define SEHON_NOT_WRITTEN 5

#define EPUB_CONTAINER "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n\
<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">\n\
  <rootfiles>\n\
    <rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/>\n\
  </rootfiles>\n\
</container>"
#define EPUB_MIMETYPE "application/epub+zip"

static int add(mz_zip_archive *zip, const char *name, const void *data, size_t size, mz_uint level) {
    return mz_zip_writer_add_mem(zip, name, data, size, level) ? 1 : 0;
}

static int write_epub(const MOBIRawml *rawml, const char *zipfile) {
    mz_zip_archive zip;
    memset(&zip, 0, sizeof(mz_zip_archive));
    if (!mz_zip_writer_init_file(&zip, zipfile, 0)) { return SEHON_NOT_WRITTEN; }
    int ok = add(&zip, "mimetype", EPUB_MIMETYPE, sizeof(EPUB_MIMETYPE) - 1, MZ_NO_COMPRESSION)
          && add(&zip, "META-INF/container.xml", EPUB_CONTAINER, sizeof(EPUB_CONTAINER) - 1, (mz_uint) MZ_DEFAULT_COMPRESSION);
    char partname[256];
    /* the text of the book */
    for (MOBIPart *curr = rawml->markup; ok && curr != NULL; curr = curr->next) {
        MOBIFileMeta file_meta = mobi_get_filemeta_by_type(curr->type);
        snprintf(partname, sizeof(partname), "OEBPS/part%05zu.%s", curr->uid, file_meta.extension);
        ok = add(&zip, partname, curr->data, curr->size, (mz_uint) MZ_DEFAULT_COMPRESSION);
    }
    /* style sheets and their like; the first flow is the raw text itself */
    for (MOBIPart *curr = rawml->flow ? rawml->flow->next : NULL; ok && curr != NULL; curr = curr->next) {
        MOBIFileMeta file_meta = mobi_get_filemeta_by_type(curr->type);
        snprintf(partname, sizeof(partname), "OEBPS/flow%05zu.%s", curr->uid, file_meta.extension);
        ok = add(&zip, partname, curr->data, curr->size, (mz_uint) MZ_DEFAULT_COMPRESSION);
    }
    /* pictures, fonts, and the package file and the contents libmobi makes */
    for (MOBIPart *curr = rawml->resources; ok && curr != NULL; curr = curr->next) {
        MOBIFileMeta file_meta = mobi_get_filemeta_by_type(curr->type);
        if (curr->size == 0) { continue; }
        if (file_meta.type == T_OPF) {
            snprintf(partname, sizeof(partname), "OEBPS/content.opf");
        } else {
            snprintf(partname, sizeof(partname), "OEBPS/resource%05zu.%s", curr->uid, file_meta.extension);
        }
        ok = add(&zip, partname, curr->data, curr->size, (mz_uint) MZ_DEFAULT_COMPRESSION);
    }
    if (ok) { ok = mz_zip_writer_finalize_archive(&zip) ? 1 : 0; }
    if (!mz_zip_writer_end(&zip)) { ok = 0; }
    return ok ? SEHON_OK : SEHON_NOT_WRITTEN;
}

int sehon_mobi_to_epub(const char *input, const char *output) {
    MOBIData *m = mobi_init();
    if (m == NULL) { return SEHON_NO_BOOK; }
    FILE *file = fopen(input, "rb");
    if (file == NULL) { mobi_free(m); return SEHON_NO_FILE; }
    MOBI_RET mobi_ret = mobi_load_file(m, file);
    fclose(file);
    if (mobi_ret != MOBI_SUCCESS) { mobi_free(m); return SEHON_NO_BOOK; }
    /* a locked book is refused, never opened */
    if (mobi_is_encrypted(m)) { mobi_free(m); return SEHON_LOCKED; }
    MOBIRawml *rawml = mobi_init_rawml(m);
    if (rawml == NULL) { mobi_free(m); return SEHON_NO_BOOK; }
    mobi_ret = mobi_parse_rawml(rawml, m);
    if (mobi_ret != MOBI_SUCCESS) { mobi_free_rawml(rawml); mobi_free(m); return SEHON_NO_TEXT; }
    int ret = write_epub(rawml, output);
    mobi_free_rawml(rawml);
    mobi_free(m);
    return ret;
}

#ifdef __ANDROID__
#include <jni.h>
JNIEXPORT jint JNICALL
Java_shiroikuma_sehon_mobi_LibMobi_convert(JNIEnv *env, jclass clazz, jstring jinput, jstring joutput) {
    (void) clazz;
    const char *input = (*env)->GetStringUTFChars(env, jinput, NULL);
    const char *output = (*env)->GetStringUTFChars(env, joutput, NULL);
    int ret = (input && output) ? sehon_mobi_to_epub(input, output) : SEHON_NO_FILE;
    if (input) { (*env)->ReleaseStringUTFChars(env, jinput, input); }
    if (output) { (*env)->ReleaseStringUTFChars(env, joutput, output); }
    return ret;
}
#endif

#ifdef SEHON_HOST
int main(int argc, char *argv[]) {
    if (argc < 3) { printf("usage: %s book.mobi out.epub\n", argv[0]); return 64; }
    int ret = sehon_mobi_to_epub(argv[1], argv[2]);
    printf("%d\n", ret);
    return ret;
}
#endif
