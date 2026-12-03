/* 内置示例分子（坐标为 SVG 用户单位；立体示例几何已与后端判定核对） */
window.EXAMPLES = [
  {
    id: 'methylbutane', label: '2-甲基丁烷',
    doc: {
      atoms: [
        { id: 0, el: 'C', x: 210, y: 420 }, { id: 1, el: 'C', x: 300, y: 370 },
        { id: 2, el: 'C', x: 390, y: 420 }, { id: 3, el: 'C', x: 480, y: 370 },
        { id: 4, el: 'C', x: 300, y: 270 }
      ],
      bonds: [
        { id: 0, a: 0, b: 1, order: 1 }, { id: 1, a: 1, b: 2, order: 1 },
        { id: 2, a: 2, b: 3, order: 1 }, { id: 3, a: 1, b: 4, order: 1 }
      ]
    }
  },
  {
    id: 'ethylmethylpentane', label: '3-乙基-2-甲基戊烷',
    doc: {
      atoms: [
        { id: 0, el: 'C', x: 150, y: 400 }, { id: 1, el: 'C', x: 260, y: 360 },
        { id: 2, el: 'C', x: 370, y: 400 }, { id: 3, el: 'C', x: 480, y: 360 },
        { id: 4, el: 'C', x: 590, y: 400 },
        { id: 5, el: 'C', x: 260, y: 250 },
        { id: 6, el: 'C', x: 370, y: 510 }, { id: 7, el: 'C', x: 480, y: 550 }
      ],
      bonds: [
        { id: 0, a: 0, b: 1, order: 1 }, { id: 1, a: 1, b: 2, order: 1 },
        { id: 2, a: 2, b: 3, order: 1 }, { id: 3, a: 3, b: 4, order: 1 },
        { id: 4, a: 1, b: 5, order: 1 }, { id: 5, a: 2, b: 6, order: 1 },
        { id: 6, a: 6, b: 7, order: 1 }
      ]
    }
  },
  {
    id: 'ebuten', label: '(E)-2-丁烯',
    doc: {
      atoms: [
        { id: 0, el: 'C', x: 360, y: 300 }, { id: 1, el: 'C', x: 430, y: 360 },
        { id: 2, el: 'C', x: 570, y: 360 }, { id: 3, el: 'C', x: 640, y: 420 }
      ],
      bonds: [
        { id: 0, a: 0, b: 1, order: 1 },
        { id: 1, a: 1, b: 2, order: 2 },
        { id: 2, a: 2, b: 3, order: 1 }
      ]
    }
  },
  {
    id: 'zbuten', label: '(Z)-2-丁烯',
    doc: {
      atoms: [
        { id: 0, el: 'C', x: 360, y: 300 }, { id: 1, el: 'C', x: 430, y: 360 },
        { id: 2, el: 'C', x: 570, y: 360 }, { id: 3, el: 'C', x: 640, y: 300 }
      ],
      bonds: [
        { id: 0, a: 0, b: 1, order: 1 },
        { id: 1, a: 1, b: 2, order: 2 },
        { id: 2, a: 2, b: 3, order: 1 }
      ]
    }
  },
  {
    id: 'r2butanol', label: '(R)-2-丁醇（楔键）',
    doc: {
      atoms: [
        { id: 0, el: 'C', x: 250, y: 430 }, { id: 1, el: 'C', x: 380, y: 430 },
        { id: 2, el: 'C', x: 510, y: 390 }, { id: 3, el: 'C', x: 640, y: 430 },
        { id: 4, el: 'O', x: 380, y: 270 }
      ],
      bonds: [
        { id: 0, a: 0, b: 1, order: 1 }, { id: 1, a: 1, b: 2, order: 1 },
        { id: 2, a: 2, b: 3, order: 1 },
        { id: 3, a: 1, b: 4, order: 1, stereo: 'wedge', wideEnd: 4 }
      ]
    }
  },
  {
    id: 'acetic', label: '乙酸',
    doc: {
      atoms: [
        { id: 0, el: 'C', x: 480, y: 360 }, { id: 1, el: 'C', x: 370, y: 360 },
        { id: 2, el: 'O', x: 540, y: 270 }, { id: 3, el: 'O', x: 540, y: 450 }
      ],
      bonds: [
        { id: 0, a: 0, b: 1, order: 1 },
        { id: 1, a: 0, b: 2, order: 2 },
        { id: 2, a: 0, b: 3, order: 1 }
      ]
    }
  },
  {
    id: 'ethylacetate', label: '乙酸乙酯',
    doc: {
      atoms: [
        { id: 0, el: 'C', x: 430, y: 380 }, { id: 1, el: 'C', x: 320, y: 380 },
        { id: 2, el: 'O', x: 430, y: 270 }, { id: 3, el: 'O', x: 540, y: 380 },
        { id: 4, el: 'C', x: 650, y: 380 }, { id: 5, el: 'C', x: 760, y: 380 }
      ],
      bonds: [
        { id: 0, a: 0, b: 1, order: 1 }, { id: 1, a: 0, b: 2, order: 2 },
        { id: 2, a: 0, b: 3, order: 1 }, { id: 3, a: 3, b: 4, order: 1 },
        { id: 4, a: 4, b: 5, order: 1 }
      ]
    }
  },
  {
    id: 'nmacetamide', label: 'N-甲基乙酰胺',
    doc: {
      atoms: [
        { id: 0, el: 'C', x: 430, y: 380 }, { id: 1, el: 'C', x: 320, y: 380 },
        { id: 2, el: 'O', x: 430, y: 270 }, { id: 3, el: 'N', x: 540, y: 380 },
        { id: 4, el: 'C', x: 650, y: 380 }
      ],
      bonds: [
        { id: 0, a: 0, b: 1, order: 1 }, { id: 1, a: 0, b: 2, order: 2 },
        { id: 2, a: 0, b: 3, order: 1 }, { id: 3, a: 3, b: 4, order: 1 }
      ]
    }
  },
  {
    id: 'cyclohexanol', label: '环己醇',
    doc: {
      atoms: [
        { id: 0, el: 'C', x: 420, y: 300 }, { id: 1, el: 'C', x: 489, y: 340 },
        { id: 2, el: 'C', x: 489, y: 420 }, { id: 3, el: 'C', x: 420, y: 460 },
        { id: 4, el: 'C', x: 351, y: 420 }, { id: 5, el: 'C', x: 351, y: 340 },
        { id: 6, el: 'O', x: 420, y: 215 }
      ],
      bonds: [
        { id: 0, a: 0, b: 1, order: 1 }, { id: 1, a: 1, b: 2, order: 1 },
        { id: 2, a: 2, b: 3, order: 1 }, { id: 3, a: 3, b: 4, order: 1 },
        { id: 4, a: 4, b: 5, order: 1 }, { id: 5, a: 5, b: 0, order: 1 },
        { id: 6, a: 0, b: 6, order: 1 }
      ]
    }
  },
  {
    id: 'ethylcyclohexane', label: '乙基环己烷',
    doc: {
      atoms: [
        { id: 0, el: 'C', x: 400, y: 310 }, { id: 1, el: 'C', x: 469, y: 350 },
        { id: 2, el: 'C', x: 469, y: 430 }, { id: 3, el: 'C', x: 400, y: 470 },
        { id: 4, el: 'C', x: 331, y: 430 }, { id: 5, el: 'C', x: 331, y: 350 },
        { id: 6, el: 'C', x: 400, y: 205 }, { id: 7, el: 'C', x: 470, y: 155 }
      ],
      bonds: [
        { id: 0, a: 0, b: 1, order: 1 }, { id: 1, a: 1, b: 2, order: 1 },
        { id: 2, a: 2, b: 3, order: 1 }, { id: 3, a: 3, b: 4, order: 1 },
        { id: 4, a: 4, b: 5, order: 1 }, { id: 5, a: 5, b: 0, order: 1 },
        { id: 6, a: 0, b: 6, order: 1 }, { id: 7, a: 6, b: 7, order: 1 }
      ]
    }
  },
  {
    id: 'nitrobenzene', label: '硝基苯',
    doc: {
      atoms: [
        { id: 0, el: 'C', x: 420, y: 300 }, { id: 1, el: 'C', x: 489, y: 340 },
        { id: 2, el: 'C', x: 489, y: 420 }, { id: 3, el: 'C', x: 420, y: 460 },
        { id: 4, el: 'C', x: 351, y: 420 }, { id: 5, el: 'C', x: 351, y: 340 },
        { id: 6, el: 'N', x: 420, y: 205 }, { id: 7, el: 'O', x: 350, y: 155 },
        { id: 8, el: 'O', x: 490, y: 155 }
      ],
      bonds: [
        { id: 0, a: 0, b: 1, order: 2 }, { id: 1, a: 1, b: 2, order: 1 },
        { id: 2, a: 2, b: 3, order: 2 }, { id: 3, a: 3, b: 4, order: 1 },
        { id: 4, a: 4, b: 5, order: 2 }, { id: 5, a: 5, b: 0, order: 1 },
        { id: 6, a: 0, b: 6, order: 1 }, { id: 7, a: 6, b: 7, order: 2 },
        { id: 8, a: 6, b: 8, order: 1 }
      ]
    }
  },
  {
    id: 'pnitrophenol', label: '4-硝基苯酚',
    doc: {
      atoms: [
        { id: 0, el: 'C', x: 480, y: 300 }, { id: 1, el: 'C', x: 549, y: 340 },
        { id: 2, el: 'C', x: 549, y: 420 }, { id: 3, el: 'C', x: 480, y: 460 },
        { id: 4, el: 'C', x: 411, y: 420 }, { id: 5, el: 'C', x: 411, y: 340 },
        { id: 6, el: 'O', x: 480, y: 205 },
        { id: 7, el: 'N', x: 480, y: 565 }, { id: 8, el: 'O', x: 415, y: 615 },
        { id: 9, el: 'O', x: 545, y: 615 }
      ],
      bonds: [
        { id: 0, a: 0, b: 1, order: 2 }, { id: 1, a: 1, b: 2, order: 1 },
        { id: 2, a: 2, b: 3, order: 2 }, { id: 3, a: 3, b: 4, order: 1 },
        { id: 4, a: 4, b: 5, order: 2 }, { id: 5, a: 5, b: 0, order: 1 },
        { id: 6, a: 0, b: 6, order: 1 },
        { id: 7, a: 3, b: 7, order: 1 }, { id: 8, a: 7, b: 8, order: 2 },
        { id: 9, a: 7, b: 9, order: 1 }
      ]
    }
  },
  {
    id: 'benzoicacid', label: '苯甲酸',
    doc: {
      atoms: [
        { id: 0, el: 'C', x: 420, y: 320 }, { id: 1, el: 'C', x: 489, y: 360 },
        { id: 2, el: 'C', x: 489, y: 440 }, { id: 3, el: 'C', x: 420, y: 480 },
        { id: 4, el: 'C', x: 351, y: 440 }, { id: 5, el: 'C', x: 351, y: 360 },
        { id: 6, el: 'C', x: 420, y: 215 }, { id: 7, el: 'O', x: 350, y: 165 },
        { id: 8, el: 'O', x: 490, y: 165 }
      ],
      bonds: [
        { id: 0, a: 0, b: 1, order: 2 }, { id: 1, a: 1, b: 2, order: 1 },
        { id: 2, a: 2, b: 3, order: 2 }, { id: 3, a: 3, b: 4, order: 1 },
        { id: 4, a: 4, b: 5, order: 2 }, { id: 5, a: 5, b: 0, order: 1 },
        { id: 6, a: 0, b: 6, order: 1 }, { id: 7, a: 6, b: 7, order: 2 },
        { id: 8, a: 6, b: 8, order: 1 }
      ]
    }
  }
];

/* 名称反查快捷词 */
window.PARSE_CHIPS = [
  '2-甲基丁烷', '3-乙基-2-甲基戊烷', '2,2,4-三甲基戊烷',
  '(2E)-丁-2-烯', '(2Z)-丁-2-烯', '(2R)-丁-2-醇', '(2S)-丁-2-醇',
  '乙醇', '乙酸', '乙酸乙酯', 'N-甲基乙酰胺', '环己醇', '乙基环己烷',
  '硝基苯', '4-硝基苯酚', '苯甲酸', '乙烷-1,2-二醇', '(2E,4Z)-己-2,4-二烯'
];
