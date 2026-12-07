package com.qidian.attendance.service;

public interface CheckProgressListener {

    CheckProgressListener NOOP = new CheckProgressListener() {
        @Override
        public void onParsed(int total) {
        }

        @Override
        public void onRow(int processed, int total, String currentIdcard) {
        }
    };

    void onParsed(int total);

    void onRow(int processed, int total, String currentIdcard);
}
