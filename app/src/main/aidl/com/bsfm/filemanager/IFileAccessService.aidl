package com.bsfm.filemanager;

interface IFileAccessService {
    void destroy() = 16777114;
    List<String> listFiles(String path);
    boolean isDirectory(String path);
    boolean createDirectory(String path);
    boolean deleteRecursively(String path);
}