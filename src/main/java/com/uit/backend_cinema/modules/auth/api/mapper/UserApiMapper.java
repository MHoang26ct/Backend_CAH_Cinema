package com.uit.backend_cinema.modules.auth.api.mapper;

import java.math.BigDecimal;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import com.uit.backend_cinema.modules.auth.api.dto.UserDTO;
import com.uit.backend_cinema.modules.auth.domain.entity.User;
import com.uit.backend_cinema.modules.auth.domain.entity.UserRank;

@Mapper(componentModel = "spring")
public interface UserApiMapper {

    @Mapping(source = "authProvider", target = "authProvider")
    @Mapping(source = "rankLevel", target = "rankLevel", qualifiedByName = "rankToString")
    @Mapping(source = "rankLevel", target = "nextRankLevel", qualifiedByName = "nextRankLevel")
    @Mapping(source = "rankLevel", target = "nextRankMinTotalPaid", qualifiedByName = "nextRankMinTotalPaid")
    UserDTO toDto(User user);

    @Named("rankToString")
    default String rankToString(UserRank rank) {
        return rank != null ? rank.name() : UserRank.SILVER.name();
    }

    @Named("nextRankLevel")
    default String nextRankLevel(UserRank rank) {
        UserRank next = nextRank(rank);
        return next != null ? next.name() : null;
    }

    @Named("nextRankMinTotalPaid")
    default BigDecimal nextRankMinTotalPaid(UserRank rank) {
        UserRank next = nextRank(rank);
        return next != null ? next.getMinTotalPaid() : null;
    }

    private static UserRank nextRank(UserRank rank) {
        return (rank != null ? rank : UserRank.SILVER).next();
    }
}

