#ifndef LAME_CONFIG_H
#define LAME_CONFIG_H

/* Android NDK configuration for libmp3lame 3.100 (encoder-only). */

#undef ABORTFP
#undef AC_APPLE_UNIVERSAL_BUILD
#undef C_ALLOCA
#undef DEBUG
#undef DECODE_ON_THE_FLY
#undef FLOAT

#undef HAVE_ALLOCA
#undef HAVE_ALLOCA_H
#undef HAVE_DLFCN_H
#undef HAVE_EFENCE
#define HAVE_ERRNO_H 1
#define HAVE_FCNTL_H 1
#define HAVE_GETTIMEOFDAY 1
#undef HAVE_ICONV

typedef float ieee754_float32_t;
typedef double ieee754_float64_t;
#undef HAVE_IEEE854_FLOAT80
typedef long double ieee854_float80_t;

#define HAVE_INT8_T 1
#define HAVE_INT16_T 1
#define HAVE_INT32_T 1
#define HAVE_INT64_T 1
#define HAVE_UINT8_T 1
#define HAVE_UINT16_T 1
#define HAVE_UINT32_T 1
#define HAVE_UINT64_T 1

#define HAVE_INTTYPES_H 1
#define HAVE_LIMITS_H 1
#undef HAVE_LINUX_SOUNDCARD_H
#undef HAVE_LONG_DOUBLE
#undef HAVE_LONG_DOUBLE_WIDER
#define HAVE_MEMCPY 1
#define HAVE_MEMORY_H 1
#undef HAVE_MPGLIB
#undef HAVE_NASM
#undef HAVE_NCURSES_TERMCAP_H
#undef HAVE_SOCKET
#define HAVE_STDINT_H 1
#define HAVE_STDLIB_H 1
#define HAVE_STRCHR 1
#define HAVE_STRINGS_H 1
#define HAVE_STRING_H 1
#define HAVE_STRTOL 1
#undef HAVE_SYS_SOUNDCARD_H
#define HAVE_SYS_STAT_H 1
#define HAVE_SYS_TIME_H 1
#define HAVE_SYS_TYPES_H 1
#undef HAVE_TERMCAP
#undef HAVE_TERMCAP_H
#define HAVE_UNISTD_H 1
#undef HAVE_XMMINTRIN_H

#define ICONV_CONST
#undef LAME_LIBRARY_BUILD
#undef LIBSNDFILE
#undef MMX_choose_table
#undef NOANALYSIS

#define PACKAGE "lame"
#define PACKAGE_BUGREPORT "lame-dev@lists.sf.net"
#define PACKAGE_NAME "lame"
#define PACKAGE_STRING "lame 3.100"
#define PACKAGE_TARNAME "lame"
#define PACKAGE_URL ""
#define PACKAGE_VERSION "3.100"
#define VERSION "3.100"

#define SIZEOF_DOUBLE 8
#define SIZEOF_FLOAT 4
#define SIZEOF_INT 4
#if defined(__LP64__)
# define SIZEOF_LONG 8
# define SIZEOF_UNSIGNED_LONG 8
#else
# define SIZEOF_LONG 4
# define SIZEOF_UNSIGNED_LONG 4
#endif
#define SIZEOF_LONG_DOUBLE __SIZEOF_LONG_DOUBLE__
#define SIZEOF_LONG_LONG 8
#define SIZEOF_SHORT 2
#define SIZEOF_UNSIGNED_INT 4
#define SIZEOF_UNSIGNED_LONG_LONG 8
#define SIZEOF_UNSIGNED_SHORT 2

#define STDC_HEADERS 1
#undef TAKEHIRO_IEEE754_HACK
#define TIME_WITH_SYS_TIME 1
#define USE_FAST_LOG 1

#undef WORDS_BIGENDIAN
#undef WITH_DMALLOC

#endif /* LAME_CONFIG_H */
