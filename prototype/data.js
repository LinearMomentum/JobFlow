/* JobFlow prototype seed data. Frontend only. */
window.JF_DATA = (() => {
  const EXAMS = {
    ap: {
      key: 'ap',
      name: '応用情報技術者',
      short: '応用情報',
      desc: '午前・選択式',
      color: 'indigo'
    },
    fe: {
      key: 'fe',
      name: '基本情報技術者',
      short: '基本情報',
      desc: '午前・選択式',
      color: 'sky'
    },
    toeic: {
      key: 'toeic',
      name: 'TOEIC',
      short: 'TOEIC',
      desc: 'Reading・選択式',
      color: 'amber'
    },
    spi: {
      key: 'spi',
      name: 'SPI',
      short: 'SPI',
      desc: '言語・非言語・選択式',
      color: 'violet'
    },
    jlpt_n1: {
      key: 'jlpt_n1',
      name: 'JLPT N1',
      short: 'JLPT N1',
      desc: '言語知識・読解・選択式',
      color: 'emerald'
    }
  };

  const MOCK_QUESTIONS = [
    '自己紹介をお願いします。',
    '志望動機を教えてください。',
    'これまでの開発経験で、最も苦労した点は何ですか？',
    'チーム内で意見が対立したとき、どのように対応しますか？',
    '得意な技術と、その技術を選ぶ理由を教えてください。',
    '5年後のキャリアプランを教えてください。',
    '日本語でのコミュニケーションで気をつけていることは何ですか？',
    '最後に、何か伝えておきたいことはありますか？'
  ];

  function seedState() {
    return {
      projects: [
        {
          id: 'p1',
          type: 'company',
          company: {
            name: '株式会社サンプルテック',
            nature: '自社開発',
            address: '東京都渋谷区道玄坂1-2-3',
            scope: 'Webサービス・業務システムの企画、開発、運用'
          },
          caseInfo: {
            title: 'Webエンジニア',
            description: '自社SaaSプロダクトのフロントエンド開発。Vue.jsを用いた画面実装、API連携、UI改善を担当。'
          },
          selfIntro: {
            final:
              'はじめまして、李と申します。\n' +
              'これまでWebアプリケーション開発を中心に、要件整理から設計、実装、運用改善まで一貫して携わってまいりました。\n' +
              '特に、業務システムの刷新案件では、関係者間の調整を行いながら、限られた期間でリリースまで導いた経験があります。\n' +
              '御社のWebエンジニアのポジションでは、この経験を活かし、プロダクトの成長に貢献したいと考えております。',
            pending: null,
            attachments: [{ name: '自己紹介_サンプルテック.docx' }]
          },
          aiChat: [
            {
              role: 'user',
              type: '复盘',
              content: '生成本轮面试复盘。',
              at: '2026-11-05 18:10'
            },
            {
              role: 'ai',
              type: '复盘',
              content:
                '复盘已生成。整体表达清晰，技术经验与岗位匹配度较高。下一轮建议补充「为什么选择这家公司」的具体理由，并把项目成果量化。',
              at: '2026-11-05 18:11'
            }
          ],
          rounds: [
            {
              id: 'r1',
              name: '第一轮',
              date: '2026-11-05',
              duration: 45,
              reverseQuestions: [
                { id: 'rq1', text: '入社後3か月で期待される役割を教えてください。' },
                { id: 'rq2', text: '現在の開発チームの体制と、使用している技術スタックについて教えてください。' },
                { id: 'rq3', text: '評価制度やキャリアパスの考え方について教えてください。' }
              ],
              qa: [
                {
                  id: 'qa1',
                  question: 'まずは自己紹介をお願いします。',
                  answer:
                    'これまでWeb開発を中心に、要件定義から設計、実装、運用まで一貫して携わってきました。直近では業務システムの刷新案件で、関係者調整と段階的なリリースを担当しました。',
                  jpQuestion: 'まずは自己紹介をお願いします。',
                  jpAnswer:
                    'これまでWeb開発を中心に、要件定義から設計、実装、運用まで一貫して携わってまいりました。直近では業務システムの刷新案件で、関係者調整と段階的なリリースを担当しました。'
                },
                {
                  id: 'qa2',
                  question: 'これまでで最も苦労した案件は何ですか？',
                  answer:
                    '基幹システムの刷新で、業務部門と開発部門の認識がずれていたことです。課題を一覧化し、優先順位を合意した上で、2週間単位でリリースする形に変えました。',
                  jpQuestion: 'これまでで最も苦労した案件は何ですか？',
                  jpAnswer:
                    '基幹システムの刷新案件で、業務部門と開発部門の認識がずれていたことに苦労しました。課題を一覧化し、優先順位を合意した上で、2週間単位でリリースする形に変えました。'
                },
                {
                  id: 'qa3',
                  question: 'なぜ当社を志望しましたか？',
                  answer:
                    '自社プロダクトを持ち、開発から運用まで関われる点に魅力を感じました。また、ユーザーに近い立場で改善を回せる環境で、これまでの経験を活かせると考えています。',
                  jpQuestion: 'なぜ当社を志望しましたか？',
                  jpAnswer:
                    '自社プロダクトを持ち、開発から運用まで関われる点に魅力を感じました。また、ユーザーに近い立場で改善を回せる環境で、これまでの経験を活かせると考えております。'
                }
              ],
              review:
                '【总体评价】\n' +
                '本轮共记录3个问答。回答整体结构清楚，能够用具体项目支撑观点，和岗位的匹配度较高。\n\n' +
                '【做得好的地方】\n' +
                '- 自我介绍中把「需求整理 → 设计 → 实现 → 运用改善」串成了一条完整经验线。\n' +
                '- 苦労した案件的回答有具体动作，不是泛泛而谈。\n\n' +
                '【需要改进】\n' +
                '- 志望动机中「为什么是这家公司」还不够具体，建议补充对产品或服务本身的理解。\n' +
                '- 项目成果可以量化，例如缩短了多少时间、减少了多少返工。\n\n' +
                '【下一轮建议】\n' +
                '- 准备1个能说明「你如何推动团队达成共识」的短故事。\n' +
                '- 把自我介绍控制在90秒左右，先给结论，再补细节。',
              reviewAt: '2026-11-05 18:20'
            },
            {
              id: 'r2',
              name: '第二轮',
              date: '2026-11-12',
              duration: 60,
              reverseQuestions: [
                { id: 'rq4', text: '入社後、最初に任される業務の範囲を教えてください。' },
                { id: 'rq5', text: 'チーム内で技術的な意思決定を行う際のプロセスを教えてください。' }
              ],
              qa: [],
              review: ''
            }
          ],
          updatedAt: '2026-11-12 20:15'
        },
        {
          id: 'p2',
          type: 'case',
          company: {
            name: '株式会社オレンジシステム',
            nature: 'SES / 受託開発',
            address: '東京都港区芝浦4-5-6',
            scope: '基幹業務システムの受託開発、システム運用支援'
          },
          caseInfo: {
            title: 'Javaエンジニア / 基幹システム刷新',
            description:
              '金融系クライアントの基幹システム刷新案件。Spring Bootを用いたAPI開発、既存システムとの連携、テスト設計を担当。'
          },
          selfIntro: {
            final:
              'はじめまして、李と申します。\n' +
              'Javaを中心に、業務系システムの開発を約5年担当してまいりました。\n' +
              '直近では基幹システムの刷新案件で、API設計から結合テストまで一貫して携わり、関係者との調整を進めながらリリースまで導きました。',
            pending: {
              text:
                'はじめまして、李と申します。\n' +
                'Javaを中心に業務系システムの開発に携わってまいりました。\n' +
                '御社の「Javaエンジニア / 基幹システム刷新」では、これまでのAPI設計・連携テストの経験を活かし、早期に貢献できると考えております。',
              generating: false,
              createdAt: '2026-11-18 21:10'
            },
            attachments: []
          },
          aiChat: [
            {
              role: 'user',
              type: '改写',
              content: '基于历史项目改写这个案件的自我介绍。',
              at: '2026-11-18 21:10'
            },
            {
              role: 'ai',
              type: '改写',
              content:
                '已生成待采纳版本。重点强化了Java经验与基幹システム刷新案件的匹配度，并压缩了自我介绍长度。',
              at: '2026-11-18 21:11'
            }
          ],
          rounds: [
            {
              id: 'r1',
              name: '第一轮',
              date: '2026-11-18',
              duration: 40,
              reverseQuestions: [
                { id: 'rq6', text: '案件の開発体制と、上流工程の関わり方を教えてください。' },
                { id: 'rq7', text: '既存システムとの連携で、特に注意している点は何ですか？' }
              ],
              qa: [],
              review: ''
            }
          ],
          updatedAt: '2026-11-18 21:11'
        },
        {
          id: 'p3',
          type: 'company',
          company: {
            name: 'グローバルソリューションズ株式会社',
            nature: '外資系IT',
            address: '東京都千代田区丸の内7-8-9',
            scope: 'クラウドインテグレーション、データ基盤構築、ITコンサルティング'
          },
          caseInfo: {
            title: 'クラウドエンジニア',
            description: ''
          },
          selfIntro: {
            final: '',
            pending: null,
            attachments: []
          },
          aiChat: [],
          rounds: [
            {
              id: 'r1',
              name: '第一轮',
              date: '2026-11-20',
              duration: 30,
              reverseQuestions: [],
              qa: [],
              review: ''
            }
          ],
          updatedAt: '2026-11-17 09:40'
        }
      ],
      interviews: [
        {
          id: 'm1',
          status: 'done',
          startedAt: '2026-11-12 20:00',
          endedAt: '2026-11-12 20:25',
          messages: [
            { role: 'ai', text: '自己紹介をお願いします。' },
            {
              role: 'user',
              text:
                'これまでWeb開発を中心に、要件定義から設計、実装、運用まで一貫して携わってきました。直近では基幹システムの刷新案件を担当しました。',
              jpAnswer:
                'これまでWeb開発を中心に、要件定義から設計、実装、運用まで一貫して携わってまいりました。直近では基幹システムの刷新案件を担当しました。'
            },
            { role: 'ai', text: '志望動機を教えてください。' },
            {
              role: 'user',
              text:
                '自社プロダクトを持ち、開発から運用まで関われる点に魅力を感じています。ユーザーに近い立場で改善を回せる環境で働きたいです。',
              jpAnswer:
                '自社プロダクトを持ち、開発から運用まで関われる点に魅力を感じております。ユーザーに近い立場で改善を回せる環境で働きたいと考えております。'
            },
            { role: 'ai', text: 'これまでの開発経験で、最も苦労した点は何ですか？' },
            {
              role: 'user',
              text:
                '業務部門と開発部門の認識がずれていたことです。課題を一覧化し、優先順位を合意して、2週間単位でリリースする形に変えました。',
              jpAnswer:
                '業務部門と開発部門の認識がずれていたことです。課題を一覧化し、優先順位を合意した上で、2週間単位でリリースする形に変えました。'
            }
          ],
          feedback:
            '【总体评价】\n' +
            '本次模拟面试共完成3题。回答有具体经验支撑，整体逻辑清楚。\n\n' +
            '【做得好的地方】\n' +
            '- 自我介绍和项目经验能够对应起来。\n' +
            '- 苦労した点の回答に、課題整理から合意形成までの具体行動がある。\n\n' +
            '【需要改进】\n' +
            '- 志望動機の「为什么是这家公司」还可以更具体。\n' +
            '- 回答开头可以先给结论，再展开背景。\n\n' +
            '【下一步建议】\n' +
            '- 用30秒版本练习「结论 → 理由 → 例子」的结构。\n' +
            '- 准备一个关于团队协作的追问。',
          report:
            '# 模拟面试总结报告\n\n' +
            '## 本次概况\n' +
            '- 形式：文字模拟面试\n' +
            '- 题目数：3题\n' +
            '- 语言：日语提问 / 中文作答\n\n' +
            '## 主要收获\n' +
            '1. 能够用具体项目说明自己的经验。\n' +
            '2. 对困难场景有一定的结构化表达。\n\n' +
            '## 下一次练习重点\n' +
            '1. 志望動機の企業固有性。\n' +
            '2. 回答の結論ファースト。\n' +
            '3. 数字を用いた成果説明。'
        }
      ],
      questions: [
        {
          id: 'q_ap_1',
          exam: 'ap',
          section: '午前',
          year: '2025春',
          questionNo: '1',
          category: 'システム構成',
          text: 'MTBFが900時間、MTTRが100時間のシステムの稼働率はどれか。',
          options: ['80%', '90%', '95%', '99%'],
          answer: 'B',
          explanation: '稼働率 = MTBF ÷（MTBF + MTTR）= 900 ÷ 1,000 = 0.9（90%）。',
          sourceUrl: '',
          externalId: 'ap-2025s-1',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_ap_2',
          exam: 'ap',
          section: '午前',
          year: '2025春',
          questionNo: '2',
          category: 'オペレーティングシステム',
          text: '二つのトランザクションが互いに相手のロック解除を待ち続ける状態を何というか。',
          options: ['デッドロック', 'ライブロック', 'スタベーション', 'スラッシング'],
          answer: 'A',
          explanation: '互いに相手の資源解放を待ち続け、処理が進まなくなる状態をデッドロックという。',
          sourceUrl: '',
          externalId: 'ap-2025s-2',
          wrong: true,
          aiExplanation: ''
        },
        {
          id: 'q_ap_3',
          exam: 'ap',
          section: '午前',
          year: '2025春',
          questionNo: '3',
          category: 'データベース',
          text: 'SQLのGROUP BY句の説明として適切なものはどれか。',
          options: [
            '指定した列の値が同じ行をグループ化する',
            '指定した列の値を昇順に並べ替える',
            '指定した条件に合う行だけを抽出する',
            '指定した列の重複行を削除する'
          ],
          answer: 'A',
          explanation: 'GROUP BYは指定した列の値が同じ行をグループにまとめ、集計関数と組み合わせて使う。',
          sourceUrl: '',
          externalId: 'ap-2025s-3',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_ap_4',
          exam: 'ap',
          section: '午前',
          year: '2025春',
          questionNo: '4',
          category: 'セキュリティ',
          text: '公開鍵暗号方式を用いた電子署名の説明として適切なものはどれか。',
          options: [
            '送信者の公開鍵で署名し、受信者の秘密鍵で検証する',
            '送信者の秘密鍵で署名し、送信者の公開鍵で検証する',
            '受信者の公開鍵で署名し、受信者の秘密鍵で検証する',
            '共通鍵で署名し、同じ共通鍵で検証する'
          ],
          answer: 'B',
          explanation: '電子署名は送信者の秘密鍵で署名し、送信者の公開鍵で検証する。これにより本人性と改ざん検知を実現する。',
          sourceUrl: '',
          externalId: 'ap-2025s-4',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_ap_5',
          exam: 'ap',
          section: '午前',
          year: '2025春',
          questionNo: '5',
          category: 'マネジメント',
          text: 'アローダイアグラムにおいて、プロジェクトの最短完了時間を決める経路を何というか。',
          options: ['クリティカルパス', 'マイルストーン', 'スコープパス', 'ベースライン'],
          answer: 'A',
          explanation: '',
          sourceUrl: '',
          externalId: 'ap-2025s-5',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_fe_1',
          exam: 'fe',
          section: '午前',
          year: '2025春',
          questionNo: '1',
          category: '基礎理論',
          text: '10進数の13を2進数で表したものはどれか。',
          options: ['1011', '1100', '1101', '1110'],
          answer: 'C',
          explanation: '13 = 8 + 4 + 1 なので、2進数では 1101 になる。',
          sourceUrl: '',
          externalId: 'fe-2025s-1',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_fe_2',
          exam: 'fe',
          section: '午前',
          year: '2025春',
          questionNo: '2',
          category: 'アルゴリズム',
          text: '後入れ先出し（LIFO）のデータ構造はどれか。',
          options: ['スタック', 'キュー', 'リンクリスト', 'ハッシュテーブル'],
          answer: 'A',
          explanation: 'スタックは最後に追加したデータを最初に取り出すLIFO構造。キューはFIFO。',
          sourceUrl: '',
          externalId: 'fe-2025s-2',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_fe_3',
          exam: 'fe',
          section: '午前',
          year: '2025春',
          questionNo: '3',
          category: 'データベース',
          text: 'データベースの正規化の目的として適切なものはどれか。',
          options: [
            'データの重複や更新時の不整合を防ぐ',
            'データの暗号化強度を高める',
            'クエリの実行速度を必ず向上させる',
            'バックアップの取得回数を減らす'
          ],
          answer: 'A',
          explanation: '正規化はデータの重複を排除し、更新時の不整合を防ぐために行う。',
          sourceUrl: '',
          externalId: 'fe-2025s-3',
          wrong: true,
          aiExplanation: ''
        },
        {
          id: 'q_fe_4',
          exam: 'fe',
          section: '午前',
          year: '2025春',
          questionNo: '4',
          category: 'ネットワーク',
          text: 'ファイアウォールの説明として適切なものはどれか。',
          options: [
            '内部ネットワークと外部ネットワークの間で通信を制御する',
            'データを圧縮して転送速度を向上させる',
            '複数のサーバに処理を分散させる',
            'ディスクの障害に備えてデータを二重化する'
          ],
          answer: 'A',
          explanation: 'ファイアウォールは通信の通過可否をルールに基づいて制御し、内部ネットワークを保護する。',
          sourceUrl: '',
          externalId: 'fe-2025s-4',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_fe_5',
          exam: 'fe',
          section: '午前',
          year: '2025春',
          questionNo: '5',
          category: '企業会計',
          text: '売上高が1,000万円、固定費が300万円、変動費率が60%のとき、損益分岐点売上高はどれか。',
          options: ['600万円', '700万円', '750万円', '800万円'],
          answer: 'C',
          explanation: '',
          sourceUrl: '',
          externalId: 'fe-2025s-5',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_toeic_1',
          exam: 'toeic',
          section: 'Reading Part 5',
          year: '2025',
          questionNo: '1',
          category: '文法',
          text: 'The meeting ___ at 10 a.m. tomorrow.',
          options: ['begin', 'begins', 'beginning', 'begun'],
          answer: 'B',
          explanation: '主語The meetingは単数なので、現在形の三人称単数形beginsが適切。',
          sourceUrl: '',
          externalId: 'toeic-2025-1',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_toeic_2',
          exam: 'toeic',
          section: 'Reading Part 5',
          year: '2025',
          questionNo: '2',
          category: '前置詞',
          text: 'Please submit the report ___ Friday.',
          options: ['by', 'until', 'since', 'during'],
          answer: 'A',
          explanation: '期限を表す場合はbyを用いる。untilは動作の継続、sinceは起点、duringは期間を表す。',
          sourceUrl: '',
          externalId: 'toeic-2025-2',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_toeic_3',
          exam: 'toeic',
          section: 'Reading Part 5',
          year: '2025',
          questionNo: '3',
          category: '語彙',
          text: 'Our new product has been well received by ___.',
          options: ['customer', 'customers', 'custom', 'customize'],
          answer: 'B',
          explanation: 'byの後には名詞が必要で、文脈上複数の顧客を指すcustomersが適切。',
          sourceUrl: '',
          externalId: 'toeic-2025-3',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_toeic_4',
          exam: 'toeic',
          section: 'Reading Part 5',
          year: '2025',
          questionNo: '4',
          category: '文法',
          text: 'The manager asked the team to ___ the proposal.',
          options: ['review', 'reviews', 'reviewed', 'reviewing'],
          answer: 'A',
          explanation: 'ask O to doの形なので、toの後には動詞の原形reviewが入る。',
          sourceUrl: '',
          externalId: 'toeic-2025-4',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_toeic_5',
          exam: 'toeic',
          section: 'Reading Part 5',
          year: '2025',
          questionNo: '5',
          category: '比較',
          text: 'Due to the delay, the shipment will arrive ___ than expected.',
          options: ['late', 'later', 'latest', 'lately'],
          answer: 'B',
          explanation: '',
          sourceUrl: '',
          externalId: 'toeic-2025-5',
          wrong: true,
          aiExplanation: ''
        },
        {
          id: 'q_jlpt_1',
          exam: 'jlpt_n1',
          section: '読解',
          year: '2025',
          questionNo: '1',
          category: '読解',
          passage: {
            text: '次の文章を読んで、後の問いに答えなさい。\n\n技術の進歩は、私たちの生活を便利にする一方で、これまで当たり前だと考えられてきた仕事の意味を問い直させる。重要なのは、変化を恐れて現状を維持することではなく、変化の中で何を守り、何を新しく生み出すかを見極めることである。'
          },
          text: '筆者の考えに最も近いものはどれか。',
          options: [
            '技術の進歩に合わせて、伝統的な仕事はすべてなくすべきだ',
            '変化を受け入れながら、守るべき価値と新しい可能性を見極めるべきだ',
            '技術の進歩を止めて、これまでの生活を維持すべきだ',
            '仕事の意味は技術によって決まるため、個人が考える必要はない'
          ],
          answer: 'B',
          explanation: '本文は、変化を恐れて現状維持するのではなく、何を守り何を生み出すかを見極めることが重要だと述べている。',
          sourceUrl: '',
          externalId: 'jlpt-2025-reading-1',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_jlpt_2',
          exam: 'jlpt_n1',
          section: '読解',
          year: '2025',
          questionNo: '2',
          category: '読解',
          passage: {
            text: '次の文章を読んで、後の問いに答えなさい。\n\n技術の進歩は、私たちの生活を便利にする一方で、これまで当たり前だと考えられてきた仕事の意味を問い直させる。重要なのは、変化を恐れて現状を維持することではなく、変化の中で何を守り、何を新しく生み出すかを見極めることである。'
          },
          text: '「変化の中で何を守り、何を新しく生み出すか」とあるが、筆者が重視していることは何か。',
          options: [
            '変化の速度をできるだけ遅くすること',
            '技術の利便性だけを追求すること',
            '変化の中で価値を見極める判断力',
            '過去の仕事をそのまま残すこと'
          ],
          answer: 'C',
          explanation: '筆者は変化そのものより、変化の中で守るものと新しく生み出すものを見極める判断を重視している。',
          sourceUrl: '',
          externalId: 'jlpt-2025-reading-2',
          wrong: true,
          aiExplanation: ''
        },
        {
          id: 'q_spi_1',
          exam: 'spi',
          section: '言語',
          year: '',
          questionNo: '1',
          category: '言語',
          text: '次の言葉の反対語として最も適切なものはどれか。　「簡潔」',
          options: ['明瞭', '冗長', '短縮', '質素'],
          answer: 'B',
          explanation: '簡潔は無駄がなく短いことを表す。反対語は、無駄が多く長いことを表す「冗長」。',
          sourceUrl: '',
          externalId: 'spi-language-1',
          wrong: false,
          aiExplanation: ''
        },
        {
          id: 'q_spi_2',
          exam: 'spi',
          section: '非言語',
          year: '',
          questionNo: '2',
          category: '非言語',
          text: '原価800円の商品に25%の利益を見込んで定価を付けた。定価はいくらか。',
          options: ['900円', '1,000円', '1,050円', '1,200円'],
          answer: 'B',
          explanation: '定価 = 原価 × (1 + 利益率) = 800 × 1.25 = 1,000円。',
          sourceUrl: '',
          externalId: 'spi-nonlanguage-1',
          wrong: false,
          aiExplanation: ''
        }
      ],
      qualifications: [
        { id: 'qual_1', name: '基本情報技術者', date: '2024-06-10', score: '合格' },
        { id: 'qual_2', name: 'TOEIC L&R', date: '2025-03-15', score: '780' }
      ],
      settings: {
        aiConfigured: true,
        endpoint: 'https://api.example.com/v1',
        apiKey: 'sk-demo-••••••••',
        model: 'gpt-4o-mini',
        uiLanguage: 'zh'
      }
    };
  }

  return { EXAMS, MOCK_QUESTIONS, seedState };
})();
