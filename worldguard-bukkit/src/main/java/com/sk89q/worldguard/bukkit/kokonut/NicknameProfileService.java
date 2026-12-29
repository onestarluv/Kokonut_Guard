package com.sk89q.worldguard.bukkit.kokonut;

import com.google.common.collect.ImmutableList;
import com.sk89q.worldguard.util.profile.Profile;
import com.sk89q.worldguard.util.profile.resolver.ProfileService;
import kr.gomsv.kokonutCore.api.util.ServerNicknameUtil;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 에고버스: 영역 주인·멤버 명령어가 별명도 받게 한다. 별명을 먼저 찾고 나머지만 원래 조회(계정명)로 넘긴다.
 * 찾은 별명은 입력한 이름 그대로 돌려주며(호출한 쪽이 이름으로 짝을 맞춤) 이름 캐시에 넣지 않는다.
 * DB 를 읽으므로 원래처럼 작업 스레드에서 부른다.
 */
public final class NicknameProfileService implements ProfileService {
    private static final Logger LOGGER = Logger.getLogger(NicknameProfileService.class.getName());
    private final ProfileService accounts;

    public NicknameProfileService(ProfileService accounts) {
        this.accounts = accounts;
    }

    @Nullable
    private static Profile byNickname(String name) {
        try {
            UUID id = ServerNicknameUtil.nicknameToUuid(name);
            return id == null ? null : new Profile(id, name);
        } catch (LinkageError | RuntimeException unavailable) {
            LOGGER.log(Level.WARNING, "별명을 조회하지 못해 계정명으로만 찾습니다: " + name, unavailable);
            return null;
        }
    }

    @Override
    public int getIdealRequestLimit() {
        return accounts.getIdealRequestLimit();
    }

    @Nullable
    @Override
    public Profile findByName(String name) throws IOException, InterruptedException {
        Profile found = byNickname(name);
        return found != null ? found : accounts.findByName(name);
    }

    @Override
    public ImmutableList<Profile> findAllByName(Iterable<String> names) throws IOException, InterruptedException {
        ImmutableList.Builder<Profile> found = ImmutableList.builder();
        List<String> rest = new ArrayList<>();
        for (String name : names) {
            Profile profile = byNickname(name);
            if (profile != null) found.add(profile);
            else rest.add(name);
        }
        if (!rest.isEmpty()) found.addAll(accounts.findAllByName(rest));
        return found.build();
    }

    @Override
    public void findAllByName(Iterable<String> names, Predicate<Profile> consumer) throws IOException, InterruptedException {
        for (Profile profile : findAllByName(names)) {
            if (!consumer.test(profile)) return;
        }
    }

    @Nullable
    @Override
    public Profile findByUuid(UUID uuid) throws IOException, InterruptedException {
        return accounts.findByUuid(uuid);
    }

    @Override
    public ImmutableList<Profile> findAllByUuid(Iterable<UUID> uuids) throws IOException, InterruptedException {
        return accounts.findAllByUuid(uuids);
    }

    @Override
    public void findAllByUuid(Iterable<UUID> uuids, Predicate<Profile> consumer) throws IOException, InterruptedException {
        accounts.findAllByUuid(uuids, consumer);
    }
}
