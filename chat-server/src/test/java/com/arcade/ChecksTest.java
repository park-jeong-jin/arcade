package com.arcade;

import com.arcade.chat.NicknamesCheck;
import com.arcade.room.RoomCheck;
import org.junit.jupiter.api.Test;

/** main으로 짠 확인용 코드를 mvn test에서도 돌린다. 실패하면 AssertionError로 끝난다 */
class ChecksTest {

    @Test
    void rooms() {
        RoomCheck.main(new String[0]);
    }

    @Test
    void nicknames() {
        NicknamesCheck.main(new String[0]);
    }
}
