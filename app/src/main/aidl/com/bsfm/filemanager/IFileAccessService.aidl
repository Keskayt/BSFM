package com.bsfm.filemanager;

interface IFileAccessService {
    void destroy() = 16777114;
    List<String> listFiles(String path) = 1;
    boolean isDirectory(String path) = 2;
    boolean createDirectory(String path) = 3;
    boolean deleteRecursively(String path) = 4;
}