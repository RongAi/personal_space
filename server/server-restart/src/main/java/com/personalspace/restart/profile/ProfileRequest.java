package com.personalspace.restart.profile;

/**
 * 保存「我的现状」的请求体。
 *
 * @param version 0 表示新建；大于 0 时用于乐观锁校验
 * @param profile 六组档案
 */
public record ProfileRequest(Long version, ProfilePayload profile) {
}
