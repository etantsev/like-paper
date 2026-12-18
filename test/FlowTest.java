package ru.tantsev.likepaper;

import static ru.tantsev.likepaper.Flow.*;

public final class FlowTest {
    public static void main(String[] args) {
        assert initial(false,false)==TRY;
        assert initial(false,true)==HOME;
        assert initial(true,false)==HOME;
        assert initial(true,true)==HOME;
        assert resume(ACCESS,false)==ACCESS;
        assert resume(ACCESS,true)==READY;
        assert resume(READY,false)==ACCESS;
        assert resume(OPTIONS,true)==OPTIONS;
        assert back(ACCESS,false)==TRY;
        assert back(READY,false)==TRY;
        assert back(ACCESS,true)==HOME;
        assert back(TRY,true)==HOME;
        assert back(OPTIONS,true)==HOME;
        assert back(HOME,true)==-1;
        System.out.println("Onboarding transitions OK");
    }
}
