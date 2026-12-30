# Screen verification

30 December 2026: all 447 offline screens were drawn again with the final code (1,856 pictures, 0 findings). The 40 that had changed were compared with design version 2 by eye, then the accepted pictures were renewed. The pages of the Firebase edition whose texts differ have pictures of their own (looks-edition.tsv). The rest of this page is the earlier record.

The route analyzer found 447 reachable screens out of 447. Both saved emulator lists contain 447 entries, with empty and populated books. These runs predate the latest OCR changes. The Firebase-only pages are outside this count.

The saved Compose checkpoint covers 1,856 renderings including variants. Running `python3 -I scripts/visual.py "$PWD" status` reported zero outstanding comparisons and zero findings in that checkpoint. The older emulator images cover 1,788 base combinations across English, Hindi, light and dark. They predate the design refresh. Their historical findings remain in the [matrix](SCREEN_IMPLEMENTATION_MATRIX.csv), including translation warnings. Review the flagged screens again on the current build before visual sign-off.

The matrix reports interaction tests found in source separately from saved screen-open results. A route opening successfully does not establish that every action works. The [screenshot manifest](SCREENSHOT_MANIFEST.csv) lists the saved emulator image hashes. Both design directories passed their respective SHA256SUMS checks.
